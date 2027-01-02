#!/usr/bin/env bash
# EduTrack Microservices — single-command local launcher
# Usage: ./scripts/edutrack.sh {start|stop|restart|status|logs|help} [options]

set -euo pipefail

ROOT_DIR="${EDUTRACK_ROOT_DIR:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
LOG_DIR="${EDUTRACK_LOG_DIR:-$ROOT_DIR/logs}"
PID_DIR="${EDUTRACK_PID_DIR:-$LOG_DIR/pids}"

# Colors (disabled automatically when output is not a TTY)
if [[ -t 1 ]]; then
  GREEN='\033[0;32m'
  YELLOW='\033[1;33m'
  RED='\033[0;31m'
  CYAN='\033[0;36m'
  BOLD='\033[1m'
  NC='\033[0m'
else
  GREEN='' YELLOW='' RED='' CYAN='' BOLD='' NC=''
fi

# Ordered backend services: name:port:health_path
BACKEND_SERVICES=(
  "identity-service:8085:/actuator/health/readiness"
  "student-service:8081:/actuator/health/readiness"
  "classroom-service:8082:/actuator/health/readiness"
  "activity-service:8083:/actuator/health/readiness"
  "grade-service:8084:/actuator/health/readiness"
  "notification-service:8086:/actuator/health/readiness"
  "api-gateway:8080:/actuator/health/readiness"
)

INFRA_PORTS=(
  "student-db:5433"
  "classroom-db:5434"
  "activity-db:5435"
  "grade-db:5436"
  "identity-db:5437"
  "notification-db:5438"
  "rabbitmq-amqp:5672"
  "rabbitmq-ui:15672"
)

mkdir -p "$LOG_DIR" "$PID_DIR"

port_open() {
  local port="$1"
  (exec 3<>"/dev/tcp/127.0.0.1/$port") >/dev/null 2>&1 \
    || (exec 3<>"/dev/tcp/localhost/$port") >/dev/null 2>&1
}

http_ready() {
  local port="$1"
  local path="$2"
  local code
  code="$(curl -s -o /dev/null -w "%{http_code}" --max-time 2 "http://localhost:${port}${path}" || echo "000")"
  [[ "$code" == "200" || "$code" == "204" || "$code" == "301" || "$code" == "302" ]]
}

pid_alive() {
  local pid="$1"
  if [[ ! "$pid" =~ ^[0-9]+$ ]] || ! kill -0 "$pid" >/dev/null 2>&1; then
    return 1
  fi
  local state
  state="$(ps -o stat= -p "$pid" 2>/dev/null | tr -d '[:space:]' || true)"
  [[ -n "$state" && "${state:0:1}" != "Z" ]]
}

process_pgid() {
  local pid="$1"
  ps -o pgid= -p "$pid" 2>/dev/null | tr -d '[:space:]' || true
}

process_start_time() {
  local pid="$1"
  if [[ -r "/proc/${pid}/stat" ]]; then
    # Field 22 in /proc/<pid>/stat is monotonic start time in clock ticks (immune to clock jumps)
    awk -F') ' '{split($2, f, " "); print f[20]}' "/proc/${pid}/stat" 2>/dev/null || true
  else
    ps -o lstart= -p "$pid" 2>/dev/null | tr -s ' ' '_' | sed 's/^_//;s/_$//' || true
  fi
}

process_cmdline() {
  local pid="$1"
  ps -o args= -p "$pid" 2>/dev/null || true
}

write_pid_record() {
  local name="$1"
  local pid="$2"
  local signature="${3:-$name}"
  local pgid="" start_time="" tries=0
  # Wait briefly for setsid child to become its own process-group leader (avoids fork/exec race)
  while (( tries < 10 )); do
    pgid="$(process_pgid "$pid")"
    if [[ "$pgid" == "$pid" ]] || ! pid_alive "$pid"; then
      break
    fi
    sleep 0.05
    tries=$((tries + 1))
  done
  [[ -z "$pgid" ]] && pgid="$pid"
  start_time="$(process_start_time "$pid")"
  printf '%s|%s|%s|%s\n' "$pid" "$pgid" "$start_time" "$signature" > "$PID_DIR/$name.pid"
}

read_pid() {
  local name="$1"
  local pid_file="$PID_DIR/$name.pid"
  if [[ -f "$pid_file" ]]; then
    local raw pid
    IFS= read -r raw < "$pid_file" || true
    pid="${raw%%|*}"
    if [[ "$pid" =~ ^[0-9]+$ ]]; then
      echo "$pid"
    fi
  fi
}

# Validates that a PID file still points to the same managed EduTrack process group
# rather than a dead or recycled unrelated OS process.
verify_managed_pid() {
  local pid="$1"
  local expected_pgid="$2"
  local expected_start="$3"
  local expected_sig="$4"

  if ! pid_alive "$pid"; then
    return 1
  fi

  local actual_pgid actual_start actual_cmd
  actual_pgid="$(process_pgid "$pid")"
  actual_start="$(process_start_time "$pid")"
  actual_cmd="$(process_cmdline "$pid")"

  # Require process-group leader ownership when setsid/pgid was recorded
  if [[ -n "$expected_pgid" && -n "$actual_pgid" && "$actual_pgid" != "$expected_pgid" ]]; then
    return 1
  fi

  # Guard against PID reuse via monotonic start-time check
  if [[ -n "$expected_start" && -n "$actual_start" && "$actual_start" != "$expected_start" ]]; then
    return 1
  fi

  # When legacy plain-PID files exist (no recorded start_time), require command ownership match
  if [[ -z "$expected_start" && -n "$expected_sig" ]]; then
    case "$actual_cmd" in
      *"$expected_sig"*|*mvnw*|*spring-boot*|*java*|*vite*|*expo*|*npm*|*node*) ;;
      *) return 1 ;;
    esac
  fi

  return 0
}

report_port_owner() {
  local port="$1"
  if command -v ss >/dev/null 2>&1; then
    ss -ltnp "sport = :${port}" 2>/dev/null | awk 'NR>1 {print $6}' | head -n 1 || true
  elif command -v lsof >/dev/null 2>&1; then
    lsof -nP -iTCP:"${port}" -sTCP:LISTEN 2>/dev/null | awk 'NR==2 {print $1 " (PID " $2 ")"}' || true
  fi
}

wait_for_port() {
  local label="$1"
  local port="$2"
  local timeout="${3:-45}"
  local poll_interval="${EDUTRACK_PORT_POLL_INTERVAL:-1}"
  local elapsed=0
  while ! port_open "$port"; do
    if (( elapsed >= timeout )); then
      echo -e "  ${RED}✗${NC} ${label} (porta ${port}) não respondeu em ${timeout}s"
      return 1
    fi
    sleep "$poll_interval"
    elapsed=$((elapsed + 1))
  done
  return 0
}

wait_for_http() {
  local name="$1"
  local port="$2"
  local path="$3"
  local timeout="${4:-90}"
  local poll_interval="${EDUTRACK_HTTP_POLL_INTERVAL:-2}"
  local elapsed=0
  local pid
  pid="$(read_pid "$name" || true)"

  while ! http_ready "$port" "$path"; do
    if [[ -n "$pid" ]] && ! pid_alive "$pid" && ! port_open "$port"; then
      echo -e "  ${RED}✗${NC} ${name} encerrou antes de ficar pronto (porta :${port}). Veja: ${BOLD}logs/${name}.log${NC}"
      tail -n 20 "$LOG_DIR/$name.log" 2>/dev/null | sed 's/^/      /' || true
      rm -f "$PID_DIR/$name.pid"
      return 1
    fi
    if (( elapsed >= timeout )); then
      echo -e "  ${RED}✗${NC} ${name} (:${port}${path}) não respondeu em ${timeout}s. Veja: ${BOLD}logs/${name}.log${NC}"
      return 1
    fi
    sleep "$poll_interval"
    elapsed=$((elapsed + poll_interval))
  done
  echo -e "  ${GREEN}✓${NC} ${BOLD}${name}${NC} pronto em http://localhost:${port}"
  return 0
}

start_infra() {
  if [[ ! -f "$ROOT_DIR/.env" ]]; then
    echo -e "${YELLOW}Aviso:${NC} arquivo .env não encontrado. Copiando de .env.example..."
    cp "$ROOT_DIR/.env.example" "$ROOT_DIR/.env"
  fi

  echo -e "${CYAN}[1/4] Subindo infraestrutura Docker (6 PostgreSQL + RabbitMQ)...${NC}"
  (cd "$ROOT_DIR" && docker compose up -d)

  local entry label port
  for entry in "${INFRA_PORTS[@]}"; do
    label="${entry%%:*}"
    port="${entry##*:}"
    wait_for_port "$label" "$port" 45
  done
  echo -e "  ${GREEN}✓${NC} Todos os bancos PostgreSQL (5433–5438) e RabbitMQ (5672/15672) acessíveis."
}

warn_occupied_port() {
  local name="$1"
  local port="$2"
  local existing_pid owner
  existing_pid="$(read_pid "$name" || true)"
  if [[ -n "$existing_pid" ]] && pid_alive "$existing_pid"; then
    echo -e "  ${YELLOW}↷${NC} ${name} já está em execução na porta ${port} (PID gerenciado ${existing_pid}; pulando)."
  else
    owner="$(report_port_owner "$port")"
    if [[ -n "$owner" ]]; then
      echo -e "  ${YELLOW}⚠${NC} Porta ${port} (${name}) já está ocupada por processo externo (${owner}); pulando sem encerrar o processo alheio."
    else
      echo -e "  ${YELLOW}⚠${NC} Porta ${port} (${name}) já está ocupada por processo externo; pulando sem encerrar o processo alheio."
    fi
  fi
}

start_backend_service() {
  local name="$1"
  local port="$2"
  local log_file="$LOG_DIR/$name.log"

  if port_open "$port"; then
    warn_occupied_port "$name" "$port"
    return 0
  fi

  if [[ ! -x "$ROOT_DIR/$name/mvnw" ]]; then
    echo -e "  ${RED}✗${NC} Maven Wrapper não encontrado ou sem permissão de execução em ${name}/mvnw."
    return 1
  fi

  echo -e "  ${CYAN}→${NC} Iniciando ${BOLD}${name}${NC} (:${port})... log em logs/${name}.log"
  : > "$log_file"
  (
    cd "$ROOT_DIR/$name"
    exec setsid ./mvnw spring-boot:run >> "$log_file" 2>&1
  ) </dev/null &
  local pid=$!
  write_pid_record "$name" "$pid" "$name"
}

file_sha256() {
  local file="$1"
  if command -v sha256sum >/dev/null 2>&1; then
    sha256sum "$file" | awk '{print $1}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$file" | awk '{print $1}'
  else
    python3 -c 'import hashlib,sys; print(hashlib.sha256(open(sys.argv[1],"rb").read()).hexdigest())' "$file"
  fi
}

sync_npm_deps() {
  local app_name="$1"
  local app_dir="$ROOT_DIR/$app_name"
  local lock_file="$app_dir/package-lock.json"
  local node_modules_dir="$app_dir/node_modules"
  local stamp_file="$node_modules_dir/.edutrack-lock.sha256"

  if [[ ! -f "$lock_file" ]]; then
    return 0
  fi

  local current_hash recorded_hash=""
  current_hash="$(file_sha256 "$lock_file")"
  if [[ -f "$stamp_file" ]]; then
    IFS= read -r recorded_hash < "$stamp_file" || true
  fi

  if [[ ! -d "$node_modules_dir" || "$recorded_hash" != "$current_hash" ]]; then
    echo -e "  ${YELLOW}→${NC} Sincronizando dependências de ${BOLD}${app_name}${NC} (npm ci — package-lock.json atualizado)..."
    (cd "$app_dir" && npm ci)
    mkdir -p "$node_modules_dir"
    printf '%s\n' "$current_hash" > "$stamp_file"
  fi
}

start_frontend() {
  local log_file="$LOG_DIR/frontend.log"

  if port_open 5173; then
    warn_occupied_port "frontend" 5173
    return 0
  fi

  sync_npm_deps "frontend"

  echo -e "  ${CYAN}→${NC} Iniciando ${BOLD}frontend${NC} (EduTrack Web :5173)... log em logs/frontend.log"
  : > "$log_file"
  (
    cd "$ROOT_DIR/frontend"
    exec setsid npm run dev -- --strictPort >> "$log_file" 2>&1
  ) </dev/null &
  local pid=$!
  write_pid_record "frontend" "$pid" "frontend"
}

start_mobile() {
  local log_file="$LOG_DIR/mobile.log"

  if port_open 8088; then
    warn_occupied_port "mobile" 8088
    return 0
  fi

  sync_npm_deps "mobile"

  echo -e "  ${CYAN}→${NC} Iniciando ${BOLD}mobile${NC} (Boletim+ Expo Web :8088)... log em logs/mobile.log"
  : > "$log_file"
  (
    cd "$ROOT_DIR/mobile"
    exec setsid env EXPO_NO_TELEMETRY=1 npx expo start --web --port 8088 >> "$log_file" 2>&1
  ) </dev/null &
  local pid=$!
  write_pid_record "mobile" "$pid" "mobile"
}

stop_service() {
  local name="$1"
  local pid_file="$PID_DIR/$name.pid"

  if [[ ! -f "$pid_file" ]]; then
    return 0
  fi

  local raw="" pid="" pgid="" start_time="" sig=""
  IFS= read -r raw < "$pid_file" || true
  rm -f "$pid_file"

  if [[ -z "$raw" ]]; then
    return 0
  fi

  if [[ "$raw" == *"|"* ]]; then
    IFS='|' read -r pid pgid start_time sig <<< "$raw"
  else
    pid="$raw"
    pgid="$raw"
    start_time=""
    sig="$name"
  fi

  if [[ ! "$pid" =~ ^[0-9]+$ ]]; then
    echo -e "  ${YELLOW}⚠${NC} Arquivo PID inválido para ${name} ignorado e removido."
    return 0
  fi

  if ! pid_alive "$pid"; then
    echo -e "  ${YELLOW}↷${NC} PID obsoleto (${pid}) de ${name} já não está ativo; registro limpo."
    return 0
  fi

  if ! verify_managed_pid "$pid" "$pgid" "$start_time" "$sig"; then
    echo -e "  ${YELLOW}⚠${NC} PID ${pid} em ${name}.pid não corresponde ao grupo/processo gerenciado do EduTrack; ignorado para evitar encerrar processo alheio."
    return 0
  fi

  local target_pgid="${pgid:-$pid}"
  echo -e "  ${YELLOW}■${NC} Parando ${BOLD}${name}${NC} (PGID ${target_pgid})..."
  kill -TERM -- "-$target_pgid" >/dev/null 2>&1 || kill -TERM "$pid" >/dev/null 2>&1 || true

  local waited=0
  local stop_timeout="${EDUTRACK_STOP_TIMEOUT:-8}"
  while (kill -0 -- "-$target_pgid" >/dev/null 2>&1 || pid_alive "$pid") && (( waited < stop_timeout )); do
    sleep 1
    waited=$((waited + 1))
  done

  if kill -0 -- "-$target_pgid" >/dev/null 2>&1 || pid_alive "$pid"; then
    kill -KILL -- "-$target_pgid" >/dev/null 2>&1 || kill -KILL "$pid" >/dev/null 2>&1 || true
  fi
}

cmd_start() {
  local with_web=true
  local with_mobile=true
  local run_seed=false
  local skip_docker=false

  local arg
  for arg in "$@"; do
    case "$arg" in
      --backend-only) with_web=false; with_mobile=false ;;
      --no-web)       with_web=false ;;
      --no-mobile)    with_mobile=false ;;
      --seed)         run_seed=true ;;
      --no-docker)    skip_docker=true ;;
      *)
        echo -e "${RED}Opção desconhecida:${NC} $arg"
        cmd_help
        exit 1
        ;;
    esac
  done

  if [[ "$skip_docker" == false ]]; then
    start_infra
  fi

  echo -e "\n${CYAN}[2/4] Iniciando os 7 microsserviços Spring Boot em paralelo...${NC}"
  local entry name port path
  for entry in "${BACKEND_SERVICES[@]}"; do
    IFS=':' read -r name port _ <<< "$entry"
    start_backend_service "$name" "$port"
  done

  if [[ "$with_web" == true || "$with_mobile" == true ]]; then
    echo -e "\n${CYAN}[3/4] Iniciando clientes Web / Mobile...${NC}"
    if [[ "$with_web" == true ]]; then
      start_frontend
    fi
    if [[ "$with_mobile" == true ]]; then
      start_mobile
    fi
  else
    echo -e "\n${CYAN}[3/4] Clientes Web/Mobile ignorados (--backend-only).${NC}"
  fi

  echo -e "\n${CYAN}[4/4] Aguardando serviços ficarem prontos...${NC}"
  local failed=0
  for entry in "${BACKEND_SERVICES[@]}"; do
    IFS=':' read -r name port path <<< "$entry"
    if ! wait_for_http "$name" "$port" "$path" 90; then
      failed=1
    fi
  done

  if [[ "$with_web" == true ]]; then
    wait_for_http "frontend" 5173 "/" 45 || failed=1
  fi
  if [[ "$with_mobile" == true ]]; then
    wait_for_http "mobile" 8088 "/" 60 || failed=1
  fi

  if [[ "$run_seed" == true && "$failed" -eq 0 ]]; then
    echo -e "\n${CYAN}Populando dados sintéticos (scripts/seed-demo-data.py)...${NC}"
    python3 "$ROOT_DIR/scripts/seed-demo-data.py"
  fi

  echo -e "\n${BOLD}================ EduTrack — URLs locais ================${NC}"
  [[ "$with_web" == true ]]    && echo -e "  EduTrack Web:          ${GREEN}http://localhost:5173${NC}"
  [[ "$with_mobile" == true ]] && echo -e "  Boletim+ Mobile (Web): ${GREEN}http://localhost:8088${NC}"
  echo -e "  API Gateway (unified): ${GREEN}http://localhost:8080/api${NC} (health: /gateway/health)"
  echo -e "  RabbitMQ Management:   ${GREEN}http://localhost:15672${NC}"
  echo -e "  identity-service:      http://localhost:8085/swagger-ui/index.html"
  echo -e "  student-service:       http://localhost:8081/swagger-ui/index.html"
  echo -e "  classroom-service:     http://localhost:8082/swagger-ui/index.html"
  echo -e "  activity-service:      http://localhost:8083/swagger-ui/index.html"
  echo -e "  grade-service:         http://localhost:8084/swagger-ui/index.html"
  echo -e "  notification-service:  http://localhost:8086/swagger-ui/index.html"
  echo -e "${BOLD}========================================================${NC}"
  echo -e "Comandos úteis: ${BOLD}./scripts/edutrack.sh status${NC} | ${BOLD}./scripts/edutrack.sh logs <servico>${NC} | ${BOLD}./scripts/edutrack.sh stop${NC}"

  return "$failed"
}

cmd_stop() {
  local with_docker=false
  local target=""

  local arg
  for arg in "$@"; do
    case "$arg" in
      --with-docker) with_docker=true ;;
      *)             target="$arg" ;;
    esac
  done

  if [[ -n "$target" ]]; then
    stop_service "$target"
    echo -e "${GREEN}✓${NC} ${target} parado."
    return 0
  fi

  echo -e "${CYAN}Parando serviços iniciados pelo script...${NC}"
  stop_service "mobile"
  stop_service "frontend"
  local entry name
  for entry in "${BACKEND_SERVICES[@]}"; do
    IFS=':' read -r name _ _ <<< "$entry"
    stop_service "$name"
  done

  if [[ "$with_docker" == true ]]; then
    echo -e "${CYAN}Parando containers Docker (mantendo todos os volumes e dados)...${NC}"
    (cd "$ROOT_DIR" && docker compose stop)
  else
    echo -e "${YELLOW}Nota:${NC} containers Docker (PostgreSQL + RabbitMQ) continuam ativos. Use ${BOLD}stop --with-docker${NC} para pausá-los."
  fi
  echo -e "${GREEN}✓${NC} Encerramento concluído."
}

cmd_restart() {
  local target="${1:-}"
  if [[ -z "$target" ]]; then
    cmd_stop
    shift || true
    cmd_start "$@"
    return $?
  fi

  stop_service "$target"
  case "$target" in
    frontend)
      start_frontend
      wait_for_http "frontend" 5173 "/" 45
      ;;
    mobile)
      start_mobile
      wait_for_http "mobile" 8088 "/" 60
      ;;
    *)
      local found=false entry name port path
      for entry in "${BACKEND_SERVICES[@]}"; do
        IFS=':' read -r name port path <<< "$entry"
        if [[ "$name" == "$target" ]]; then
          found=true
          start_backend_service "$name" "$port"
          wait_for_http "$name" "$port" "$path" 90
          break
        fi
      done
      if [[ "$found" == false ]]; then
        echo -e "${RED}Serviço desconhecido:${NC} $target"
        exit 1
      fi
      ;;
  esac
}

cmd_status() {
  printf "\n%b%-24s %-8s %-10s %-10s%b\n" "$BOLD" "SERVIÇO" "PORTA" "STATUS" "PID" "$NC"
  printf "%-24s %-8s %-10s %-10s\n" "------------------------" "--------" "----------" "----------"

  local entry name port path pid client
  for entry in "${BACKEND_SERVICES[@]}"; do
    IFS=':' read -r name port path <<< "$entry"
    pid="$(read_pid "$name" || true)"
    if http_ready "$port" "$path"; then
      printf "%-24s %-8s %b%-10s%b %-10s\n" "$name" "$port" "$GREEN" "UP" "$NC" "${pid:-external}"
    elif port_open "$port"; then
      printf "%-24s %-8s %b%-10s%b %-10s\n" "$name" "$port" "$YELLOW" "STARTING" "$NC" "${pid:-external}"
    else
      printf "%-24s %-8s %b%-10s%b %-10s\n" "$name" "$port" "$RED" "DOWN" "$NC" "-"
    fi
  done

  for client in "frontend:5173:/" "mobile:8088:/"; do
    IFS=':' read -r name port path <<< "$client"
    pid="$(read_pid "$name" || true)"
    if http_ready "$port" "$path"; then
      printf "%-24s %-8s %b%-10s%b %-10s\n" "$name" "$port" "$GREEN" "UP" "$NC" "${pid:-external}"
    elif port_open "$port"; then
      printf "%-24s %-8s %b%-10s%b %-10s\n" "$name" "$port" "$YELLOW" "STARTING" "$NC" "${pid:-external}"
    else
      printf "%-24s %-8s %b%-10s%b %-10s\n" "$name" "$port" "$RED" "DOWN" "$NC" "-"
    fi
  done

  echo ""
  printf "%b%-24s %-8s %-10s%b\n" "$BOLD" "INFRAESTRUTURA" "PORTA" "STATUS" "$NC"
  printf "%-24s %-8s %-10s\n" "------------------------" "--------" "----------"
  local label
  for entry in "${INFRA_PORTS[@]}"; do
    label="${entry%%:*}"
    port="${entry##*:}"
    if port_open "$port"; then
      printf "%-24s %-8s %b%-10s%b\n" "$label" "$port" "$GREEN" "UP" "$NC"
    else
      printf "%-24s %-8s %b%-10s%b\n" "$label" "$port" "$RED" "DOWN" "$NC"
    fi
  done
  echo ""
}

cmd_logs() {
  local target="${1:-}"
  if [[ -n "$target" ]]; then
    local file="$LOG_DIR/$target.log"
    if [[ ! -f "$file" ]]; then
      echo -e "${RED}Log não encontrado:${NC} $file"
      exit 1
    fi
    tail -f "$file"
  else
    shopt -s nullglob
    local files=("$LOG_DIR"/*.log)
    if [[ ${#files[@]} -eq 0 ]]; then
      echo -e "${YELLOW}Nenhum arquivo de log em logs/. Inicie os serviços primeiro.${NC}"
      exit 0
    fi
    tail -f "${files[@]}"
  fi
}

cmd_sync_deps() {
  echo -e "${CYAN}Verificando sincronização determinística de dependências npm (frontend e mobile)...${NC}"
  sync_npm_deps "frontend"
  sync_npm_deps "mobile"
  echo -e "${GREEN}✓${NC} Dependências npm sincronizadas com package-lock.json."
}

cmd_help() {
  cat <<'EOF'
EduTrack Microservices — Orquestrador local de desenvolvimento

Uso:
  ./scripts/edutrack.sh start [opções]     Sobe Docker + 7 microsserviços (incl. API Gateway) + Web + Mobile
  ./scripts/edutrack.sh stop [opções]      Para os processos iniciados pelo script
  ./scripts/edutrack.sh restart [serviço]  Reinicia tudo ou apenas um serviço específico
  ./scripts/edutrack.sh sync-deps          Sincroniza frontend/ e mobile/ somente quando package-lock.json mudar
  ./scripts/edutrack.sh status             Exibe o status de todos os serviços e bancos
  ./scripts/edutrack.sh logs [serviço]     Acompanha logs em tempo real (Ctrl+C para sair)

Opções de 'start':
  --seed           Popula dados sintéticos (scripts/seed-demo-data.py) ao subir
  --no-mobile      Não inicia o Boletim+ Mobile (Expo Web :8088)
  --no-web         Não inicia o EduTrack Web (:5173)
  --backend-only   Sobe apenas Docker + os 7 microsserviços Spring Boot
  --no-docker      Pula 'docker compose up -d'

Opções de 'stop':
  --with-docker    Também pausa os containers Docker (docker compose stop, sem apagar volumes)

Exemplos:
  ./scripts/edutrack.sh start --seed
  ./scripts/edutrack.sh status
  ./scripts/edutrack.sh logs notification-service
  ./scripts/edutrack.sh restart grade-service
  ./scripts/edutrack.sh stop
EOF
}

main() {
  local command="${1:-help}"
  shift || true

  case "$command" in
    start)     cmd_start "$@" ;;
    stop)      cmd_stop "$@" ;;
    restart)   cmd_restart "$@" ;;
    sync-deps) cmd_sync_deps "$@" ;;
    status)    cmd_status "$@" ;;
    logs)    cmd_logs "$@" ;;
    help|-h|--help) cmd_help ;;
    *)
      echo -e "${RED}Comando desconhecido:${NC} $command"
      cmd_help
      exit 1
      ;;
  esac
}

if [[ "${BASH_SOURCE[0]}" == "$0" ]]; then
  main "$@"
fi
