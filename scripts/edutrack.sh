#!/usr/bin/env bash
# EduTrack Microservices — single-command local launcher
# Usage: ./scripts/edutrack.sh {start|stop|restart|status|logs|help} [options]

set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
LOG_DIR="$ROOT_DIR/logs"
PID_DIR="$LOG_DIR/pids"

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
  "identity-service:8085:/auth/health"
  "student-service:8081:/v3/api-docs"
  "classroom-service:8082:/v3/api-docs"
  "activity-service:8083:/v3/api-docs"
  "grade-service:8084:/v3/api-docs"
  "notification-service:8086:/v3/api-docs"
  "api-gateway:8080:/gateway/health"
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
  [[ -n "$pid" ]] && kill -0 "$pid" >/dev/null 2>&1
}

read_pid() {
  local name="$1"
  local pid_file="$PID_DIR/$name.pid"
  if [[ -f "$pid_file" ]]; then
    cat "$pid_file"
  fi
}

wait_for_port() {
  local label="$1"
  local port="$2"
  local timeout="${3:-45}"
  local elapsed=0
  while ! port_open "$port"; do
    if (( elapsed >= timeout )); then
      echo -e "  ${RED}✗${NC} ${label} (porta ${port}) não respondeu em ${timeout}s"
      return 1
    fi
    sleep 1
    ((elapsed++))
  done
  return 0
}

wait_for_http() {
  local name="$1"
  local port="$2"
  local path="$3"
  local timeout="${4:-90}"
  local elapsed=0
  local pid
  pid="$(read_pid "$name" || true)"

  while ! http_ready "$port" "$path"; do
    if [[ -n "$pid" ]] && ! pid_alive "$pid" && ! port_open "$port"; then
      echo -e "  ${RED}✗${NC} ${name} encerrou antes de ficar pronto. Veja: ${BOLD}logs/${name}.log${NC}"
      tail -n 20 "$LOG_DIR/$name.log" 2>/dev/null | sed 's/^/      /'
      return 1
    fi
    if (( elapsed >= timeout )); then
      echo -e "  ${RED}✗${NC} ${name} (:${port}${path}) não respondeu em ${timeout}s. Veja: ${BOLD}logs/${name}.log${NC}"
      return 1
    fi
    sleep 2
    ((elapsed += 2))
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

  for entry in "${INFRA_PORTS[@]}"; do
    local label="${entry%%:*}"
    local port="${entry##*:}"
    wait_for_port "$label" "$port" 45
  done
  echo -e "  ${GREEN}✓${NC} Todos os bancos PostgreSQL (5433–5438) e RabbitMQ (5672/15672) acessíveis."
}

start_backend_service() {
  local name="$1"
  local port="$2"
  local log_file="$LOG_DIR/$name.log"
  local pid_file="$PID_DIR/$name.pid"

  if port_open "$port"; then
    echo -e "  ${YELLOW}↷${NC} ${name} já está escutando na porta ${port} (pulando)."
    return 0
  fi

  echo -e "  ${CYAN}→${NC} Iniciando ${BOLD}${name}${NC} (:${port})... log em logs/${name}.log"
  : > "$log_file"
  (
    cd "$ROOT_DIR/$name"
    exec setsid ./mvnw spring-boot:run >> "$log_file" 2>&1
  ) </dev/null &
  local pid=$!
  echo "$pid" > "$pid_file"
}

start_frontend() {
  local log_file="$LOG_DIR/frontend.log"
  local pid_file="$PID_DIR/frontend.pid"

  if port_open 5173; then
    echo -e "  ${YELLOW}↷${NC} frontend (EduTrack Web) já está escutando na porta 5173 (pulando)."
    return 0
  fi

  if [[ ! -d "$ROOT_DIR/frontend/node_modules" ]]; then
    echo -e "  ${YELLOW}→${NC} Instalando dependências do frontend (npm ci)..."
    (cd "$ROOT_DIR/frontend" && npm ci)
  fi

  echo -e "  ${CYAN}→${NC} Iniciando ${BOLD}frontend${NC} (EduTrack Web :5173)... log em logs/frontend.log"
  : > "$log_file"
  (
    cd "$ROOT_DIR/frontend"
    exec setsid npm run dev -- --strictPort >> "$log_file" 2>&1
  ) </dev/null &
  echo $! > "$pid_file"
}

start_mobile() {
  local log_file="$LOG_DIR/mobile.log"
  local pid_file="$PID_DIR/mobile.pid"

  if port_open 8088; then
    echo -e "  ${YELLOW}↷${NC} mobile (Boletim+ Expo Web) já está escutando na porta 8088 (pulando)."
    return 0
  fi

  if [[ ! -d "$ROOT_DIR/mobile/node_modules" ]]; then
    echo -e "  ${YELLOW}→${NC} Instalando dependências do mobile (npm ci)..."
    (cd "$ROOT_DIR/mobile" && npm ci)
  fi

  echo -e "  ${CYAN}→${NC} Iniciando ${BOLD}mobile${NC} (Boletim+ Expo Web :8088)... log em logs/mobile.log"
  : > "$log_file"
  (
    cd "$ROOT_DIR/mobile"
    exec setsid env EXPO_NO_TELEMETRY=1 npx expo start --web --port 8088 >> "$log_file" 2>&1
  ) </dev/null &
  echo $! > "$pid_file"
}

stop_service() {
  local name="$1"
  local pid_file="$PID_DIR/$name.pid"

  if [[ ! -f "$pid_file" ]]; then
    return 0
  fi

  local pid
  pid="$(cat "$pid_file")"
  rm -f "$pid_file"

  if [[ -z "$pid" ]]; then
    return 0
  fi

  # Kill the entire process group (-$pid) created by setsid so Maven+Java or npm+Vite/Expo all stop cleanly
  if kill -0 -- "-$pid" >/dev/null 2>&1 || kill -0 "$pid" >/dev/null 2>&1; then
    echo -e "  ${YELLOW}■${NC} Parando ${BOLD}${name}${NC} (PGID ${pid})..."
    kill -TERM -- "-$pid" >/dev/null 2>&1 || kill -TERM "$pid" >/dev/null 2>&1 || true
    local waited=0
    while (kill -0 -- "-$pid" >/dev/null 2>&1 || kill -0 "$pid" >/dev/null 2>&1) && (( waited < 8 )); do
      sleep 1
      ((waited++))
    done
    if kill -0 -- "-$pid" >/dev/null 2>&1 || kill -0 "$pid" >/dev/null 2>&1; then
      kill -KILL -- "-$pid" >/dev/null 2>&1 || kill -KILL "$pid" >/dev/null 2>&1 || true
    fi
  fi
}

cmd_start() {
  local with_web=true
  local with_mobile=true
  local run_seed=false
  local skip_docker=false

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
      local found=false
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
  printf "\n${BOLD}%-24s %-8s %-10s %-10s${NC}\n" "SERVIÇO" "PORTA" "STATUS" "PID"
  printf "%-24s %-8s %-10s %-10s\n" "------------------------" "--------" "----------" "----------"

  for entry in "${BACKEND_SERVICES[@]}"; do
    IFS=':' read -r name port path <<< "$entry"
    local pid
    pid="$(read_pid "$name" || true)"
    if http_ready "$port" "$path"; then
      printf "%-24s %-8s ${GREEN}%-10s${NC} %-10s\n" "$name" "$port" "UP" "${pid:-external}"
    elif port_open "$port"; then
      printf "%-24s %-8s ${YELLOW}%-10s${NC} %-10s\n" "$name" "$port" "STARTING" "${pid:-external}"
    else
      printf "%-24s %-8s ${RED}%-10s${NC} %-10s\n" "$name" "$port" "DOWN" "-"
    fi
  done

  for client in "frontend:5173:/" "mobile:8088:/"; do
    IFS=':' read -r name port path <<< "$client"
    local pid
    pid="$(read_pid "$name" || true)"
    if http_ready "$port" "$path"; then
      printf "%-24s %-8s ${GREEN}%-10s${NC} %-10s\n" "$name" "$port" "UP" "${pid:-external}"
    elif port_open "$port"; then
      printf "%-24s %-8s ${YELLOW}%-10s${NC} %-10s\n" "$name" "$port" "STARTING" "${pid:-external}"
    else
      printf "%-24s %-8s ${RED}%-10s${NC} %-10s\n" "$name" "$port" "DOWN" "-"
    fi
  done

  echo ""
  printf "${BOLD}%-24s %-8s %-10s${NC}\n" "INFRAESTRUTURA" "PORTA" "STATUS"
  printf "%-24s %-8s %-10s\n" "------------------------" "--------" "----------"
  for entry in "${INFRA_PORTS[@]}"; do
    local label="${entry%%:*}"
    local port="${entry##*:}"
    if port_open "$port"; then
      printf "%-24s %-8s ${GREEN}%-10s${NC}\n" "$label" "$port" "UP"
    else
      printf "%-24s %-8s ${RED}%-10s${NC}\n" "$label" "$port" "DOWN"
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

cmd_help() {
  cat <<'EOF'
EduTrack Microservices — Orquestrador local de desenvolvimento

Uso:
  ./scripts/edutrack.sh start [opções]     Sobe Docker + 7 microsserviços (incl. API Gateway) + Web + Mobile
  ./scripts/edutrack.sh stop [opções]      Para os processos iniciados pelo script
  ./scripts/edutrack.sh restart [serviço]  Reinicia tudo ou apenas um serviço específico
  ./scripts/edutrack.sh status             Exibe o status de todos os serviços e bancos
  ./scripts/edutrack.sh logs [serviço]     Acompanha logs em tempo real (Ctrl+C para sair)

Opções de 'start':
  --seed           Popula dados sintéticos (scripts/seed-demo-data.py) ao subir
  --no-mobile      Não inicia o Boletim+ Mobile (Expo Web :8088)
  --no-web         Não inicia o EduTrack Web (:5173)
  --backend-only   Sobe apenas Docker + os 6 microsserviços Spring Boot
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

COMMAND="${1:-help}"
shift || true

case "$COMMAND" in
  start)   cmd_start "$@" ;;
  stop)    cmd_stop "$@" ;;
  restart) cmd_restart "$@" ;;
  status)  cmd_status "$@" ;;
  logs)    cmd_logs "$@" ;;
  help|-h|--help) cmd_help ;;
  *)
    echo -e "${RED}Comando desconhecido:${NC} $COMMAND"
    cmd_help
    exit 1
    ;;
esac
