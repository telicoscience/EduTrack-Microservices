#!/usr/bin/env bash
set -e # Para o script imediatamente se algum comando falhar

echo "1. Criando estudante no student-service..."
STUDENT_RESPONSE=$(curl -s -w "\n%{http_code}" -X POST http://localhost:8081/students \
  -H "Content-Type: application/json" \
  -d '{"name": "João Pedro", "email": "joao@escola.com"}')

HTTP_CODE=$(echo "$STUDENT_RESPONSE" | tail -n1)
BODY=$(echo "$STUDENT_RESPONSE" | sed '$d')

if [ "$HTTP_CODE" -ne 201 ]; then
  echo "ERRO: Esperado 201, recebido $HTTP_CODE"
  echo "$BODY"
  exit 1
fi

STUDENT_ID=$(echo "$BODY" | jq -r '.id')
echo "Estudante criado com ID: $STUDENT_ID"

echo "2. Consultando estudante criado..."
curl -sf "http://localhost:8081/students/$STUDENT_ID" | jq .

echo "3. Lançando nota no grade-service para o estudante $STUDENT_ID..."
curl -sf -X POST http://localhost:8084/grades \
  -H "Content-Type: application/json" \
  -d "{\"studentId\": \"$STUDENT_ID\", \"activityId\": 1, \"score\": 8.5}" | jq .

echo "Todos os testes passaram!"
