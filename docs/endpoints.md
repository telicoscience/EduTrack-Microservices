# APIs do EduTrack

## 1) student-service

- `GET /students`, `POST /students`
- `GET /students/{id}`, `PUT /students/{id}`, `DELETE /students/{id}`
- `GET /students/search?name=Ana`
- `GET /students/directory` para listar identificador, nome e matrícula

## 2) classroom-service

- `GET /classrooms`, `POST /classrooms`
- `GET /classrooms/{id}`, `PUT /classrooms/{id}`, `DELETE /classrooms/{id}`
- `POST /classrooms/{id}/students/{studentId}` e `DELETE /classrooms/{id}/students/{studentId}`
- `GET /classrooms/{id}/students` para matrículas ativas e `?history=true` para o histórico
- `GET /enrollments/active?studentId=1` para verificar vínculos ativos
- `GET /subjects`, `POST /subjects`
- `GET /academic-periods?schoolYear=2026`, `POST /academic-periods`
- `GET /classrooms/{id}/assignments`, `POST /classrooms/{id}/assignments`

O [guia do domínio acadêmico](academic-domain.md) detalha os contratos, as regras de matrícula e os vínculos de responsáveis.

# Serviços planejados

## 3) activity-service

- `POST /activities`
- `GET /activities`
- `GET /activities/classroom/{classroomId}`

### Entidade

`Activity`
- id
- title
- subject
- classroomId
- maxScore
- dueDate

---

## 4) grade-service

- `POST /grades`
- `GET /grades/student/{studentId}`
- `GET /grades/student/{studentId}/average`

### Entidade

`Grade`
- id
- studentId
- activityId
- score

---

## 5) notification-service

Consumidor RabbitMQ de:
- `student.created`
- `activity.created`
- `grade.created`

Função inicial: logging simulando envio de notificações.
