#!/usr/bin/env bash
# Run from a clean checkout with Java 21, Node, curl and Playwright installed.
set -euo pipefail
cd "$(dirname "$0")/.."
services=(student classroom activity grade identity)
ports=(8081 8082 8083 8084 8085 5173)
pids=()
logs=$(mktemp -d)
echo "Local QA logs: $logs"
cleanup() {
  for pid in "${pids[@]}"; do kill "$pid" 2>/dev/null || true; done
  wait || true
}
trap cleanup EXIT
trap 'exit 130' INT TERM
for port in "${ports[@]}"; do
  if (echo >"/dev/tcp/localhost/$port") 2>/dev/null; then
    echo "Port $port occupied. Use an isolated checkout and free ports." >&2
    exit 1
  fi
done
for name in "${services[@]}"; do
  (cd "$name-service" && ./mvnw -q test-compile dependency:build-classpath \
    -DincludeScope=test -Dmdep.outputFile=target/qa36.classpath)
done
for name in "${services[@]}"; do
  dir="$name-service/target"
  cp="$dir/test-classes:$dir/classes:$(cat "$dir/qa36.classpath")"
  java -Xmx256m -Dspring.devtools.restart.enabled=false -cp "$cp" \
    "br.com.telico.${name}_service.${name^}ServiceApplication" \
    --spring.profiles.active=test --server.address=127.0.0.1 \
    "--spring.datasource.url=jdbc:h2:mem:qa36_${name};MODE=PostgreSQL;DB_CLOSE_DELAY=-1" \
    --spring.datasource.driver-class-name=org.h2.Driver \
    --spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect \
    --spring.jpa.hibernate.ddl-auto=create-drop --app.messaging.enabled=false \
    --app.security.bootstrap-demo-users=true >"$logs/$name.log" 2>&1 &
  pids+=("$!")
done
cd frontend
export VITE_API_GATEWAY_URL='' VITE_STUDENT_API_URL=http://localhost:8081
export VITE_CLASSROOM_API_URL=http://localhost:8082 VITE_ACTIVITY_API_URL=http://localhost:8083
export VITE_GRADE_API_URL=http://localhost:8084 VITE_IDENTITY_API_URL=http://localhost:8085
node node_modules/vite/bin/vite.js --host 127.0.0.1 --strictPort >"$logs/vite.log" 2>&1 &
pids+=("$!")
for port in "${ports[@]}"; do
  for attempt in {1..90}; do
    for pid in "${pids[@]}"; do kill -0 "$pid" || exit 1; done
    if curl --noproxy '*' -s --max-time 2 "http://127.0.0.1:$port/" -o /dev/null; then break; fi
    if [[ "$attempt" == 90 ]]; then echo "Timeout on $port" >&2; exit 1; fi
    sleep 1
  done
done
EDUTRACK_DISPOSABLE=yes node --test "${1:-tests/classroom36.e2e.js}"
