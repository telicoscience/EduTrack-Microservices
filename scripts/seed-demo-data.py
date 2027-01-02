#!/usr/bin/env python3
"""
Seeds synthetic development data across all 5 EduTrack microservices so every
Boletim+ Mobile (Estudante, Responsável, Professor) and EduTrack Web flow can
be explored immediately.

Safe to run multiple times (idempotent) and uses strictly fictional data.
Never run this against a production database.
"""

import argparse
import json
import os
import sys
import urllib.error
import urllib.request

HOST = os.environ.get("EDUTRACK_API_HOST", "localhost").strip()
IDENTITY_URL = os.environ.get("IDENTITY_API_URL", f"http://{HOST}:8085").rstrip("/")
STUDENT_URL = os.environ.get("STUDENT_API_URL", f"http://{HOST}:8081").rstrip("/")
CLASSROOM_URL = os.environ.get("CLASSROOM_API_URL", f"http://{HOST}:8082").rstrip("/")
ACTIVITY_URL = os.environ.get("ACTIVITY_API_URL", f"http://{HOST}:8083").rstrip("/")
GRADE_URL = os.environ.get("GRADE_API_URL", f"http://{HOST}:8084").rstrip("/")

MANAGER_EMAIL = os.environ.get("SEED_MANAGER_EMAIL", "manager@edutrack.local")
MANAGER_PASSWORD = os.environ.get("SEED_MANAGER_PASSWORD", "Manager123!")


def api(method, url, body=None, token=None):
    headers = {"Accept": "application/json"}
    data = None
    if body is not None:
        headers["Content-Type"] = "application/json"
        data = json.dumps(body).encode("utf-8")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=10) as resp:
            raw = resp.read().decode("utf-8")
            return resp.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as err:
        raw = err.read().decode("utf-8")
        try:
            parsed = json.loads(raw) if raw else None
        except Exception:
            parsed = raw
        return err.code, parsed
    except urllib.error.URLError as err:
        print(f"[ERRO] Não foi possível conectar em {url}: {err.reason}")
        print("       Verifique se os 5 microsserviços (8081..8085) estão rodando.")
        sys.exit(1)


def expect_ok(status, payload, context):
    if status not in (200, 201):
        print(f"[ERRO] {context} falhou (HTTP {status}): {payload}")
        sys.exit(1)
    return payload


def ensure_user(token, email, full_name, password, role, users_by_email):
    existing = users_by_email.get(email.lower())
    if existing:
        return existing
    st, created = api(
        "POST",
        f"{IDENTITY_URL}/auth/users",
        {
            "email": email,
            "fullName": full_name,
            "password": password,
            "role": role,
        },
        token,
    )
    user = expect_ok(st, created, f"Criar conta sintética {email}")
    users_by_email[email.lower()] = user
    return user


def ensure_student(token, spec, existing):
    for s in existing:
        if s.get("registration") == spec["registration"] or (
            spec.get("identityUserId") and s.get("identityUserId") == spec["identityUserId"]
        ):
            st, updated = api("PUT", f"{STUDENT_URL}/students/{s['id']}", spec, token)
            return expect_ok(st, updated, f"Atualizar estudante {spec['name']}")
    st, created = api("POST", f"{STUDENT_URL}/students", spec, token)
    return expect_ok(st, created, f"Criar estudante {spec['name']}")


def ensure_guardian(token, spec, existing):
    for g in existing:
        if (g.get("email") or "").lower() == spec["email"].lower():
            st, updated = api("PUT", f"{STUDENT_URL}/guardians/{g['id']}", spec, token)
            return expect_ok(st, updated, f"Atualizar responsável {spec['name']}")
    st, created = api("POST", f"{STUDENT_URL}/guardians", spec, token)
    return expect_ok(st, created, f"Criar responsável {spec['name']}")


def ensure_relationship(token, guardian_id, student_id, rel_type="MOTHER", primary=True):
    st, rels = api(
        "GET",
        f"{STUDENT_URL}/guardian-relationships?guardianId={guardian_id}&studentId={student_id}&status=ACTIVE",
        token=token,
    )
    rels = expect_ok(st, rels, "Listar vínculos responsável-estudante")
    if rels:
        return rels[0]
    st, created = api(
        "POST",
        f"{STUDENT_URL}/guardian-relationships",
        {
            "guardianId": guardian_id,
            "studentId": student_id,
            "relationshipType": rel_type,
            "primaryGuardian": primary,
            "accessScope": "FULL_ACADEMIC_FOLLOWUP",
        },
        token,
    )
    return expect_ok(st, created, f"Vincular responsável {guardian_id} ao estudante {student_id}")


def ensure_classroom(token, spec, existing):
    for c in existing:
        if c.get("name") == spec["name"] and c.get("schoolYear") == spec["schoolYear"]:
            return c
    st, created = api("POST", f"{CLASSROOM_URL}/classrooms", spec, token)
    return expect_ok(st, created, f"Criar turma {spec['name']}")


def ensure_subject(token, spec, existing):
    for s in existing:
        if (s.get("code") or "").upper() == spec["code"].upper():
            return s
    st, created = api("POST", f"{CLASSROOM_URL}/subjects", spec, token)
    return expect_ok(st, created, f"Criar disciplina {spec['code']}")


def ensure_period(token, spec, existing):
    for p in existing:
        if (p.get("code") or "").upper() == spec["code"].upper():
            if p.get("status") == "PLANNED":
                st, act = api("PATCH", f"{CLASSROOM_URL}/academic-periods/{p['id']}/status", {"status": "ACTIVE"}, token)
                return expect_ok(st, act, f"Ativar período {spec['code']}")
            return p
    st, created = api("POST", f"{CLASSROOM_URL}/academic-periods", spec, token)
    period = expect_ok(st, created, f"Criar período {spec['code']}")
    st, act = api("PATCH", f"{CLASSROOM_URL}/academic-periods/{period['id']}/status", {"status": "ACTIVE"}, token)
    return expect_ok(st, act, f"Ativar período {spec['code']}")


def ensure_teacher(token, spec, existing):
    for t in existing:
        if (t.get("email") or "").lower() == spec["email"].lower() or (
            t.get("employeeCode") or ""
        ).upper() == spec["employeeCode"].upper():
            st, updated = api("PUT", f"{CLASSROOM_URL}/teachers/{t['id']}", spec, token)
            return expect_ok(st, updated, f"Atualizar professor {spec['name']}")
    st, created = api("POST", f"{CLASSROOM_URL}/teachers", spec, token)
    return expect_ok(st, created, f"Criar professor {spec['name']}")


def ensure_assignment(token, teacher_id, classroom_id, subject_id, period_id, weekly_hours):
    st, existing = api(
        "GET",
        f"{CLASSROOM_URL}/teaching-assignments?teacherId={teacher_id}&classroomId={classroom_id}&subjectId={subject_id}&academicPeriodId={period_id}&status=ACTIVE",
        token=token,
    )
    existing = expect_ok(st, existing, "Consultar atribuições docentes")
    if existing:
        return existing[0]
    st, created = api(
        "POST",
        f"{CLASSROOM_URL}/teaching-assignments",
        {
            "teacherId": teacher_id,
            "classroomId": classroom_id,
            "subjectId": subject_id,
            "academicPeriodId": period_id,
            "weeklyHours": weekly_hours,
        },
        token,
    )
    return expect_ok(st, created, f"Criar atribuição docente (subject={subject_id})")


def ensure_enrollment(token, student_id, classroom_id, period_id):
    st, existing = api(
        "GET",
        f"{CLASSROOM_URL}/enrollments?studentId={student_id}&academicPeriodId={period_id}&status=ACTIVE",
        token=token,
    )
    existing = expect_ok(st, existing, "Consultar matrículas")
    if existing:
        return existing[0]
    st, created = api(
        "POST",
        f"{CLASSROOM_URL}/enrollments",
        {
            "studentId": student_id,
            "classroomId": classroom_id,
            "academicPeriodId": period_id,
            "enrollmentDate": "2026-02-05",
        },
        token,
    )
    return expect_ok(st, created, f"Matricular estudante {student_id}")


def ensure_activity(token, spec, existing):
    for a in existing:
        if (
            a.get("classroomId") == spec["classroomId"]
            and a.get("subjectId") == spec["subjectId"]
            and a.get("academicPeriodId") == spec["academicPeriodId"]
            and a.get("title") == spec["title"]
            and a.get("status") != "CANCELLED"
        ):
            return a
    st, created = api("POST", f"{ACTIVITY_URL}/activities", spec, token)
    return expect_ok(st, created, f"Criar atividade {spec['title']}")


def ensure_policy(token, spec, existing):
    for p in existing:
        if (p.get("code") or "").upper() == spec["code"].upper():
            return p
    st, created = api("POST", f"{GRADE_URL}/grading-policies", spec, token)
    return expect_ok(st, created, f"Criar política {spec['code']}")


def ensure_grade(token, student_id, activity_id, score, status_name, reason, excused=False):
    st, existing = api(
        "GET",
        f"{GRADE_URL}/grades?studentId={student_id}&activityId={activity_id}",
        token=token,
    )
    existing = expect_ok(st, existing, "Consultar nota")
    if existing:
        return existing[0]
    payload = {
        "studentId": student_id,
        "activityId": activity_id,
        "score": score,
        "status": status_name,
        "reason": reason,
    }
    if excused:
        payload["excused"] = True
    st, created = api(
        "POST",
        f"{GRADE_URL}/grades",
        payload,
        token,
    )
    return expect_ok(st, created, f"Lançar nota (student={student_id}, activity={activity_id})")


def build_pilot_blueprint():
    """Deterministic 104-student synthetic school blueprint for Task 34.2 (#121)."""
    school_code = "EM-PILOT-01"
    teachers = [
        {"employeeCode": "T-PILOT-01", "name": "Prof. Helena Sintética", "email": "prof1@pilot.edutrack.local", "specialization": "Matemática"},
        {"employeeCode": "T-PILOT-02", "name": "Prof. Marcos Sintético", "email": "prof2@pilot.edutrack.local", "specialization": "Língua Portuguesa"},
        {"employeeCode": "T-PILOT-03", "name": "Prof. Clara Sintética", "email": "prof3@pilot.edutrack.local", "specialization": "Ciências"},
        {"employeeCode": "T-PILOT-04", "name": "Prof. Rafael Sintético", "email": "prof4@pilot.edutrack.local", "specialization": "História"},
        {"employeeCode": "T-PILOT-05", "name": "Prof. Beatriz Sintética", "email": "prof5@pilot.edutrack.local", "specialization": "Geografia"},
    ]
    classrooms = [
        {"name": "6º A Piloto", "grade": "6º Ano", "schoolYear": 2026, "shift": "Manhã", "capacity": 32, "schoolCode": school_code},
        {"name": "7º A Piloto", "grade": "7º Ano", "schoolYear": 2026, "shift": "Manhã", "capacity": 32, "schoolCode": school_code},
        {"name": "8º A Piloto", "grade": "8º Ano", "schoolYear": 2026, "shift": "Tarde", "capacity": 32, "schoolCode": school_code},
        {"name": "9º A Piloto", "grade": "9º Ano", "schoolYear": 2026, "shift": "Tarde", "capacity": 32, "schoolCode": school_code},
    ]
    subjects = [
        {"code": "MAT-PIL", "name": "Matemática", "description": "BNCC Matemática Piloto", "workloadHours": 80},
        {"code": "POR-PIL", "name": "Língua Portuguesa", "description": "BNCC Português Piloto", "workloadHours": 80},
        {"code": "CIE-PIL", "name": "Ciências", "description": "BNCC Ciências Piloto", "workloadHours": 60},
        {"code": "HIS-PIL", "name": "História", "description": "BNCC História Piloto", "workloadHours": 60},
        {"code": "GEO-PIL", "name": "Geografia", "description": "BNCC Geografia Piloto", "workloadHours": 60},
    ]
    periods = [
        {"code": "2026-PIL-B1", "name": "1º Bimestre 2026 (Piloto)", "schoolYear": 2026, "periodType": "BIMESTER", "startDate": "2026-02-02", "endDate": "2026-04-17", "schoolCode": school_code},
        {"code": "2026-PIL-B2", "name": "2º Bimestre 2026 (Piloto)", "schoolYear": 2026, "periodType": "BIMESTER", "startDate": "2026-04-20", "endDate": "2026-06-30", "schoolCode": school_code},
        {"code": "2026-PIL-B3", "name": "3º Bimestre 2026 (Piloto)", "schoolYear": 2026, "periodType": "BIMESTER", "startDate": "2026-08-03", "endDate": "2026-10-09", "schoolCode": school_code},
        {"code": "2026-PIL-B4", "name": "4º Bimestre 2026 (Piloto)", "schoolYear": 2026, "periodType": "BIMESTER", "startDate": "2026-10-12", "endDate": "2026-12-18", "schoolCode": school_code},
    ]
    first_names = ["Ana", "Bruno", "Camila", "Daniel", "Eduarda", "Felipe", "Gabriela", "Henrique", "Isabela", "João", "Larissa", "Mateus", "Natália"]
    last_names = ["Sintético", "Demo", "Piloto", "Fictício"]
    students = []
    idx = 1
    for c_idx, cls in enumerate(classrooms):
        for s_in_cls in range(26):
            fn = first_names[(idx - 1) % len(first_names)]
            ln = last_names[(c_idx + s_in_cls) % len(last_names)]
            students.append({
                "name": f"{fn} {ln} {idx:03d}",
                "cpf": f"000000{idx:05d}",
                "registration": f"2026-PILOT-{idx:03d}",
                "grade": cls["grade"],
                "classGroup": "A",
                "shift": cls["shift"],
                "status": "Ativo",
                "guardianName": f"Responsável Piloto {((idx - 1) // 3) + 1:02d}",
                "classroomIndex": c_idx,
                "syntheticEmail": f"student{idx:03d}@pilot.edutrack.local",
            })
            idx += 1

    guardians = []
    for g_idx in range(1, 36):
        guardians.append({
            "name": f"Responsável Piloto {g_idx:02d}",
            "email": f"guardian{g_idx:02d}@pilot.edutrack.local",
            "phone": f"1190000{g_idx:04d}",
        })

    return {
        "schoolCode": school_code,
        "teachers": teachers,
        "classrooms": classrooms,
        "subjects": subjects,
        "periods": periods,
        "students": students,
        "guardians": guardians,
    }


def seed_pilot_profile(token, users_by_email):
    """Idempotently seeds a 104-student synthetic school across all EduTrack microservices."""
    bp = build_pilot_blueprint()
    print(f"[PILOT] Semeando escola sintética {bp['schoolCode']} ({len(bp['students'])} estudantes, {len(bp['teachers'])} professores, {len(bp['classrooms'])} turmas)...")

    _, existing_students = api("GET", f"{STUDENT_URL}/students", token=token)
    existing_students = existing_students or []
    created_students = []
    for spec in bp["students"]:
        payload = {k: v for k, v in spec.items() if k not in ("classroomIndex", "syntheticEmail")}
        s = ensure_student(token, payload, existing_students)
        if not any(x.get("id") == s["id"] for x in existing_students):
            existing_students.append(s)
        created_students.append((s, spec["classroomIndex"]))

    _, existing_guardians = api("GET", f"{STUDENT_URL}/guardians", token=token)
    existing_guardians = existing_guardians or []
    created_guardians = []
    for g_spec in bp["guardians"]:
        g = ensure_guardian(token, g_spec, existing_guardians)
        if not any(x.get("id") == g["id"] for x in existing_guardians):
            existing_guardians.append(g)
        created_guardians.append(g)

    # Multi-dependent links + 1 revoked relationship edge case on student #1
    for i, (stu, _) in enumerate(created_students):
        guardian = created_guardians[min(i // 3, len(created_guardians) - 1)]
        ensure_relationship(token, guardian["id"], stu["id"], "MOTHER" if i % 2 == 0 else "FATHER", True)

    # Revoked guardian edge case (guardian #35 linked then revoked on student #1 if still active)
    revoked_guardian = created_guardians[-1]
    st_r, rels_r = api(
        "GET",
        f"{STUDENT_URL}/guardian-relationships?guardianId={revoked_guardian['id']}&studentId={created_students[0][0]['id']}",
        token=token,
    )
    rels_r = expect_ok(st_r, rels_r, "Verificar vínculo revogado piloto")
    if not rels_r:
        rel = ensure_relationship(token, revoked_guardian["id"], created_students[0][0]["id"], "LEGAL_GUARDIAN", False)
        api("PATCH", f"{STUDENT_URL}/guardian-relationships/{rel['id']}/revoke", {"reason": "Synthetic pilot revocation test"}, token)

    _, existing_classrooms = api("GET", f"{CLASSROOM_URL}/classrooms", token=token)
    existing_classrooms = existing_classrooms or []
    created_classrooms = []
    for c_spec in bp["classrooms"]:
        c = ensure_classroom(token, c_spec, existing_classrooms)
        if not any(x.get("id") == c["id"] for x in existing_classrooms):
            existing_classrooms.append(c)
        created_classrooms.append(c)

    _, existing_subjects = api("GET", f"{CLASSROOM_URL}/subjects", token=token)
    existing_subjects = existing_subjects or []
    created_subjects = []
    for s_spec in bp["subjects"]:
        sub = ensure_subject(token, s_spec, existing_subjects)
        if not any(x.get("id") == sub["id"] for x in existing_subjects):
            existing_subjects.append(sub)
        created_subjects.append(sub)

    _, existing_periods = api("GET", f"{CLASSROOM_URL}/academic-periods", token=token)
    existing_periods = existing_periods or []
    created_periods = []
    for p_spec in bp["periods"]:
        p = ensure_period(token, p_spec, existing_periods)
        if not any(x.get("id") == p["id"] for x in existing_periods):
            existing_periods.append(p)
        created_periods.append(p)

    _, existing_teachers = api("GET", f"{CLASSROOM_URL}/teachers", token=token)
    existing_teachers = existing_teachers or []
    created_teachers = []
    for t_spec in bp["teachers"]:
        t_user = ensure_user(token, t_spec["email"], t_spec["name"], "Teacher123!", "TEACHER", users_by_email)
        t_payload = dict(t_spec)
        t_payload["identityUserId"] = str(t_user["id"])
        t = ensure_teacher(token, t_payload, existing_teachers)
        if not any(x.get("id") == t["id"] for x in existing_teachers):
            existing_teachers.append(t)
        api("PATCH", f"{IDENTITY_URL}/auth/users/{t_user['id']}/link", {"linkedEntityId": t["id"]}, token)
        created_teachers.append(t)

    primary_period = created_periods[0]
    assignments = []
    for c_idx, cls in enumerate(created_classrooms):
        for s_idx, sub in enumerate(created_subjects):
            teacher = created_teachers[s_idx % len(created_teachers)]
            a = ensure_assignment(token, teacher["id"], cls["id"], sub["id"], primary_period["id"], 4)
            assignments.append((a, cls, sub))

    for stu, c_idx in created_students:
        ensure_enrollment(token, stu["id"], created_classrooms[c_idx]["id"], primary_period["id"])

    # Grading policy + sample activities + diverse grade scenarios (published, recovery, zero, draft, excused)
    _, existing_policies = api("GET", f"{GRADE_URL}/grading-policies", token=token)
    ensure_policy(
        token,
        {
            "code": "POL-2026-PILOT-B1",
            "name": "Política Piloto 2026 B1",
            "academicPeriodId": primary_period["id"],
            "passingScore": 6.0,
            "averageStrategy": "WEIGHTED_AVERAGE",
            "recoveryStrategy": "REPLACE_IF_HIGHER",
            "roundingScale": 2,
            "roundingStrategy": "HALF_UP",
            "missingGradeAsZero": False,
        },
        existing_policies or [],
    )

    for a, cls, sub in assignments[:4]:
        _, existing_acts = api("GET", f"{ACTIVITY_URL}/activities?classroomId={cls['id']}", token=token)
        act_exam = ensure_activity(
            token,
            {
                "title": f"Avaliação Bimestral - {sub['code']}",
                "description": "Avaliação sintética de escala piloto",
                "type": "EXAM",
                "status": "PUBLISHED",
                "classroomId": cls["id"],
                "subjectId": sub["id"],
                "academicPeriodId": primary_period["id"],
                "teachingAssignmentId": a["id"],
                "maxScore": 10.0,
                "weight": 2.0,
                "dueDate": "2026-03-20",
            },
            existing_acts or [],
        )
        cls_students = [stu for stu, c_idx in created_students if created_classrooms[c_idx]["id"] == cls["id"]]
        for pos, stu in enumerate(cls_students):
            if pos % 10 == 0:
                ensure_grade(token, stu["id"], act_exam["id"], 4.2, "PUBLISHED", "Pilot recovery case")
            elif pos % 10 == 1:
                ensure_grade(token, stu["id"], act_exam["id"], 0.0, "PUBLISHED", "Pilot explicit zero")
            elif pos % 10 == 2:
                ensure_grade(token, stu["id"], act_exam["id"], None, "DRAFT", "Pilot pending draft")
            elif pos % 10 == 3:
                ensure_grade(token, stu["id"], act_exam["id"], None, "PUBLISHED", "Pilot excused absence", excused=True)
            else:
                ensure_grade(token, stu["id"], act_exam["id"], 8.0, "PUBLISHED", "Pilot regular grade")

        # Multi-day attendance including <75% alert cases (first 2 students absent 3/4 days = 25% attendance)
        for day_i, date_str in enumerate(["2026-03-02", "2026-03-04", "2026-03-06", "2026-03-09"]):
            records = []
            for pos, stu in enumerate(cls_students):
                if pos < 2 and day_i < 3:
                    att_status = "ABSENT"
                else:
                    att_status = "PRESENT"
                records.append({"studentId": stu["id"], "status": att_status})
            api(
                "PUT",
                f"{CLASSROOM_URL}/attendance/assignments/{a['id']}/daily",
                {"attendanceDate": date_str, "teachingPeriods": 2, "records": records},
                token,
            )

    summary = {
        "schoolCode": bp["schoolCode"],
        "teachers": len(created_teachers),
        "classrooms": len(created_classrooms),
        "subjects": len(created_subjects),
        "periods": len(created_periods),
        "students": len(created_students),
        "guardians": len(created_guardians),
    }
    print(f"[PILOT] Concluído: {json.dumps(summary)}")
    return summary


def build_network_blueprint():
    """Deterministic 3-school synthetic education network blueprint for Issue #139."""
    schools = [
        {"code": "EM-NORTE-01", "label": "E.M. Horizonte Norte", "directorEmail": "director.norte@network.edutrack.local"},
        {"code": "EM-SUL-02", "label": "E.M. Vale do Sul", "directorEmail": "director.sul@network.edutrack.local"},
        {"code": "EM-CENTRO-03", "label": "E.M. Centro Educacional", "directorEmail": "director.centro@network.edutrack.local"},
    ]
    role_accounts = [
        {"email": "secretariat@network.edutrack.local", "fullName": "Secretaria Municipal Sintética", "role": "MANAGER"},
        {"email": "director.norte@network.edutrack.local", "fullName": "Dir. Ana Norte (Sintética)", "role": "MANAGER"},
        {"email": "director.sul@network.edutrack.local", "fullName": "Dir. Bruno Sul (Sintético)", "role": "MANAGER"},
        {"email": "director.centro@network.edutrack.local", "fullName": "Dir. Carla Centro (Sintética)", "role": "MANAGER"},
    ]
    teachers = []
    classrooms = []
    periods = []
    students = []
    guardians = []
    s_seq = 1
    for idx, sch in enumerate(schools, start=1):
        periods.append({
            "code": f"2026-NET-S{idx}",
            "name": f"1º Semestre 2026 ({sch['code']})",
            "schoolYear": 2026,
            "periodType": "SEMESTER",
            "startDate": "2026-02-02",
            "endDate": "2026-06-30",
            "schoolCode": sch["code"],
        })
        for t_i in range(1, 3):
            teachers.append({
                "employeeCode": f"T-NET-{idx}{t_i}",
                "name": f"Prof. Rede {idx}.{t_i} ({sch['code']})",
                "email": f"teacher.{idx}.{t_i}@network.edutrack.local",
                "specialization": "Matemática" if t_i == 1 else "Língua Portuguesa",
                "schoolCode": sch["code"],
            })
        for c_i, grade_lbl in enumerate(["7º Ano", "8º Ano"]):
            classrooms.append({
                "name": f"{grade_lbl} A ({sch['code']})",
                "grade": grade_lbl,
                "schoolYear": 2026,
                "shift": "Manhã" if c_i == 0 else "Tarde",
                "capacity": 30,
                "schoolCode": sch["code"],
            })
            c_global_idx = len(classrooms) - 1
            for k in range(6):
                students.append({
                    "name": f"Estudante Rede {s_seq:03d} ({sch['code']})",
                    "cpf": f"000009{s_seq:05d}",
                    "registration": f"2026-NET-{s_seq:03d}",
                    "grade": grade_lbl,
                    "classGroup": "A",
                    "shift": "Manhã" if c_i == 0 else "Tarde",
                    "status": "Ativo",
                    "guardianName": f"Responsável Rede {((s_seq - 1) // 3) + 1:02d}",
                    "classroomIndex": c_global_idx,
                    "schoolIndex": idx - 1,
                })
                s_seq += 1

    for g_i in range(1, 13):
        guardians.append({
            "name": f"Responsável Rede {g_i:02d}",
            "email": f"guardian.net.{g_i:02d}@network.edutrack.local",
            "phone": f"1191111{g_i:04d}",
        })

    subjects = [
        {"code": "MAT-NET", "name": "Matemática (Rede)", "description": "Currículo Municipal", "workloadHours": 80},
        {"code": "POR-NET", "name": "Língua Portuguesa (Rede)", "description": "Currículo Municipal", "workloadHours": 80},
    ]

    return {
        "schools": schools,
        "roleAccounts": role_accounts,
        "teachers": teachers,
        "classrooms": classrooms,
        "subjects": subjects,
        "periods": periods,
        "students": students,
        "guardians": guardians,
    }


def seed_network_profile(token, users_by_email):
    """Idempotently seeds a 3-school synthetic education network with role accounts (#139)."""
    bp = build_network_blueprint()
    print(f"[NETWORK] Semeando rede com {len(bp['schools'])} escolas sintéticas ({len(bp['students'])} estudantes)...")

    for acc in bp["roleAccounts"]:
        ensure_user(token, acc["email"], acc["fullName"], "Manager123!", acc["role"], users_by_email)

    _, existing_students = api("GET", f"{STUDENT_URL}/students", token=token)
    existing_students = existing_students or []
    created_students = []
    for spec in bp["students"]:
        payload = {k: v for k, v in spec.items() if k not in ("classroomIndex", "schoolIndex")}
        s = ensure_student(token, payload, existing_students)
        if not any(x.get("id") == s["id"] for x in existing_students):
            existing_students.append(s)
        created_students.append((s, spec["classroomIndex"], spec["schoolIndex"]))

    _, existing_guardians = api("GET", f"{STUDENT_URL}/guardians", token=token)
    existing_guardians = existing_guardians or []
    created_guardians = []
    for g_spec in bp["guardians"]:
        g_user = ensure_user(token, g_spec["email"], g_spec["name"], "Guardian123!", "GUARDIAN", users_by_email)
        g_payload = dict(g_spec, identityUserId=str(g_user["id"]))
        g = ensure_guardian(token, g_payload, existing_guardians)
        if not any(x.get("id") == g["id"] for x in existing_guardians):
            existing_guardians.append(g)
        api("PATCH", f"{IDENTITY_URL}/auth/users/{g_user['id']}/link", {"linkedEntityId": g["id"]}, token)
        created_guardians.append(g)

    for i, (stu, _, _) in enumerate(created_students):
        g = created_guardians[min(i // 3, len(created_guardians) - 1)]
        ensure_relationship(token, g["id"], stu["id"], "MOTHER", True)

    _, existing_classrooms = api("GET", f"{CLASSROOM_URL}/classrooms", token=token)
    existing_classrooms = existing_classrooms or []
    created_classrooms = []
    for c_spec in bp["classrooms"]:
        c = ensure_classroom(token, c_spec, existing_classrooms)
        if not any(x.get("id") == c["id"] for x in existing_classrooms):
            existing_classrooms.append(c)
        created_classrooms.append(c)

    _, existing_subjects = api("GET", f"{CLASSROOM_URL}/subjects", token=token)
    existing_subjects = existing_subjects or []
    created_subjects = []
    for s_spec in bp["subjects"]:
        sub = ensure_subject(token, s_spec, existing_subjects)
        if not any(x.get("id") == sub["id"] for x in existing_subjects):
            existing_subjects.append(sub)
        created_subjects.append(sub)

    _, existing_periods = api("GET", f"{CLASSROOM_URL}/academic-periods", token=token)
    existing_periods = existing_periods or []
    created_periods = []
    for p_spec in bp["periods"]:
        p = ensure_period(token, p_spec, existing_periods)
        if not any(x.get("id") == p["id"] for x in existing_periods):
            existing_periods.append(p)
        created_periods.append(p)

    _, existing_teachers = api("GET", f"{CLASSROOM_URL}/teachers", token=token)
    existing_teachers = existing_teachers or []
    created_teachers = []
    for t_spec in bp["teachers"]:
        t_user = ensure_user(token, t_spec["email"], t_spec["name"], "Teacher123!", "TEACHER", users_by_email)
        t_payload = {k: v for k, v in t_spec.items() if k != "schoolCode"}
        t_payload["identityUserId"] = str(t_user["id"])
        t = ensure_teacher(token, t_payload, existing_teachers)
        if not any(x.get("id") == t["id"] for x in existing_teachers):
            existing_teachers.append(t)
        api("PATCH", f"{IDENTITY_URL}/auth/users/{t_user['id']}/link", {"linkedEntityId": t["id"]}, token)
        created_teachers.append(t)

    for c_idx, cls in enumerate(created_classrooms):
        school_idx = c_idx // 2
        period = created_periods[school_idx]
        teacher = created_teachers[school_idx * 2 + (c_idx % 2)]
        sub = created_subjects[c_idx % len(created_subjects)]
        ensure_assignment(token, teacher["id"], cls["id"], sub["id"], period["id"], 4)

    for stu, c_idx, s_idx in created_students:
        ensure_enrollment(token, stu["id"], created_classrooms[c_idx]["id"], created_periods[s_idx]["id"])

    summary = {
        "schools": [s["code"] for s in bp["schools"]],
        "roleAccounts": len(bp["roleAccounts"]),
        "teachers": len(created_teachers),
        "classrooms": len(created_classrooms),
        "students": len(created_students),
        "guardians": len(created_guardians),
    }
    print(f"[NETWORK] Concluído: {json.dumps(summary)}")
    return summary


def parse_args(argv=None):
    parser = argparse.ArgumentParser(description="Idempotent synthetic data seeder for EduTrack Microservices.")
    parser.add_argument(
        "--profile", "--scale", dest="profile", choices=["default", "pilot", "network"], default="default",
        help="Seed profile: 'default' (3 students), 'pilot' (104 students, #121), or 'network' (3 schools, #139).",
    )
    parser.add_argument(
        "--dry-run", action="store_true",
        help="Print deterministic synthetic blueprint counts without calling live microservices.",
    )
    return parser.parse_args(argv)


def main(argv=None):
    args = parse_args(argv)
    if args.dry_run:
        if args.profile == "pilot":
            bp = build_pilot_blueprint()
            print(json.dumps({
                "profile": "pilot",
                "schoolCode": bp["schoolCode"],
                "teachers": len(bp["teachers"]),
                "classrooms": len(bp["classrooms"]),
                "subjects": len(bp["subjects"]),
                "periods": len(bp["periods"]),
                "students": len(bp["students"]),
                "guardians": len(bp["guardians"]),
            }, indent=2))
        elif args.profile == "network":
            bp = build_network_blueprint()
            print(json.dumps({
                "profile": "network",
                "schools": [s["code"] for s in bp["schools"]],
                "roleAccounts": len(bp["roleAccounts"]),
                "teachers": len(bp["teachers"]),
                "classrooms": len(bp["classrooms"]),
                "students": len(bp["students"]),
                "guardians": len(bp["guardians"]),
            }, indent=2))
        else:
            print(json.dumps({"profile": "default", "students": 3, "classrooms": 1, "teachers": 1}, indent=2))
        return

    print(f"Autenticando como MANAGER ({MANAGER_EMAIL}) em {IDENTITY_URL}...")
    st, login_data = api("POST", f"{IDENTITY_URL}/auth/login", {"email": MANAGER_EMAIL, "password": MANAGER_PASSWORD})
    login_data = expect_ok(st, login_data, "Login como MANAGER")
    token = login_data["accessToken"]

    st, users = api("GET", f"{IDENTITY_URL}/auth/users", token=token)
    users = expect_ok(st, users, "Listar contas em identity-service")
    users_by_email = {u["email"].lower(): u for u in users}

    if args.profile == "pilot":
        seed_pilot_profile(token, users_by_email)
        return
    if args.profile == "network":
        seed_network_profile(token, users_by_email)
        return

    teacher_user = ensure_user(
        token, "teacher@edutrack.local", "Prof. Helena Costa", "Teacher123!", "TEACHER", users_by_email
    )
    student_user = ensure_user(
        token, "student@edutrack.local", "Lucas Almeida", "Student123!", "STUDENT", users_by_email
    )
    guardian_user = ensure_user(
        token, "guardian@edutrack.local", "Maria Almeida", "Guardian123!", "GUARDIAN", users_by_email
    )

    print("1/5 Criando estudantes e vínculos de responsável em student-service...")
    _, existing_students = api("GET", f"{STUDENT_URL}/students", token=token)
    lucas = ensure_student(
        token,
        {
            "name": "Lucas Almeida",
            "cpf": "12345678901",
            "registration": "2026-DEMO-001",
            "grade": "8º Ano",
            "classGroup": "A",
            "shift": "Manhã",
            "status": "Ativo",
            "guardianName": "Maria Almeida",
            "averageScore": 6.7,
            "attendanceRate": 96.0,
            "identityUserId": str(student_user["id"]),
        },
        existing_students or [],
    )
    sofia = ensure_student(
        token,
        {
            "name": "Sofia Almeida",
            "cpf": "98765432109",
            "registration": "2026-DEMO-002",
            "grade": "8º Ano",
            "classGroup": "A",
            "shift": "Manhã",
            "status": "Ativo",
            "guardianName": "Maria Almeida",
            "averageScore": 8.6,
            "attendanceRate": 98.5,
        },
        existing_students or [],
    )
    davi = ensure_student(
        token,
        {
            "name": "Davi Lima",
            "cpf": "11122233344",
            "registration": "2026-DEMO-003",
            "grade": "8º Ano",
            "classGroup": "A",
            "shift": "Manhã",
            "status": "Ativo",
            "guardianName": "Roberto Lima",
            "averageScore": 7.5,
            "attendanceRate": 94.0,
        },
        existing_students or [],
    )

    api("PATCH", f"{IDENTITY_URL}/auth/users/{student_user['id']}/link", {"linkedEntityId": lucas["id"]}, token)

    _, existing_guardians = api("GET", f"{STUDENT_URL}/guardians", token=token)
    maria = ensure_guardian(
        token,
        {
            "name": "Maria Almeida",
            "email": "guardian@edutrack.local",
            "phone": "11999990001",
            "identityUserId": str(guardian_user["id"]),
        },
        existing_guardians or [],
    )
    api("PATCH", f"{IDENTITY_URL}/auth/users/{guardian_user['id']}/link", {"linkedEntityId": maria["id"]}, token)
    ensure_relationship(token, maria["id"], lucas["id"], "MOTHER", True)
    ensure_relationship(token, maria["id"], sofia["id"], "MOTHER", True)

    print("2/5 Criando turma, disciplinas, período, professora, atribuições e matrículas em classroom-service...")
    _, existing_classrooms = api("GET", f"{CLASSROOM_URL}/classrooms", token=token)
    classroom = ensure_classroom(
        token,
        {
            "name": "8º A",
            "grade": "8º Ano",
            "schoolYear": 2026,
            "shift": "Manhã",
            "capacity": 30,
            "schoolCode": "ESC-DEMO",
        },
        existing_classrooms or [],
    )

    _, existing_subjects = api("GET", f"{CLASSROOM_URL}/subjects", token=token)
    math = ensure_subject(
        token,
        {"code": "MAT-8", "name": "Matemática", "description": "Álgebra e Geometria", "workloadHours": 80},
        existing_subjects or [],
    )
    science = ensure_subject(
        token,
        {"code": "CIE-8", "name": "Ciências", "description": "Ciências Naturais", "workloadHours": 60},
        existing_subjects or [],
    )

    _, existing_periods = api("GET", f"{CLASSROOM_URL}/academic-periods", token=token)
    period = ensure_period(
        token,
        {
            "code": "2026-S1",
            "name": "1º Semestre 2026",
            "schoolYear": 2026,
            "periodType": "SEMESTER",
            "startDate": "2026-02-01",
            "endDate": "2026-06-30",
            "schoolCode": "ESC-DEMO",
        },
        existing_periods or [],
    )

    _, existing_teachers = api("GET", f"{CLASSROOM_URL}/teachers", token=token)
    helena = ensure_teacher(
        token,
        {
            "employeeCode": "T-DEMO-01",
            "name": "Prof. Helena Costa",
            "email": "teacher@edutrack.local",
            "specialization": "Matemática e Ciências",
            "identityUserId": str(teacher_user["id"]),
        },
        existing_teachers or [],
    )
    api("PATCH", f"{IDENTITY_URL}/auth/users/{teacher_user['id']}/link", {"linkedEntityId": helena["id"]}, token)

    assign_math = ensure_assignment(token, helena["id"], classroom["id"], math["id"], period["id"], 5)
    assign_sci = ensure_assignment(token, helena["id"], classroom["id"], science["id"], period["id"], 3)

    ensure_enrollment(token, lucas["id"], classroom["id"], period["id"])
    ensure_enrollment(token, sofia["id"], classroom["id"], period["id"])
    ensure_enrollment(token, davi["id"], classroom["id"], period["id"])

    print("3/5 Criando atividades avaliativas em activity-service...")
    _, existing_activities = api("GET", f"{ACTIVITY_URL}/activities?classroomId={classroom['id']}", token=token)
    act_exam = ensure_activity(
        token,
        {
            "title": "Prova Bimestral 1",
            "description": "Equações e funções",
            "type": "EXAM",
            "status": "PUBLISHED",
            "classroomId": classroom["id"],
            "subjectId": math["id"],
            "academicPeriodId": period["id"],
            "teachingAssignmentId": assign_math["id"],
            "maxScore": 10.0,
            "weight": 2.0,
            "dueDate": "2026-03-20",
        },
        existing_activities or [],
    )
    act_work = ensure_activity(
        token,
        {
            "title": "Trabalho de Álgebra",
            "description": "Lista prática em dupla",
            "type": "ASSIGNMENT",
            "status": "PUBLISHED",
            "classroomId": classroom["id"],
            "subjectId": math["id"],
            "academicPeriodId": period["id"],
            "teachingAssignmentId": assign_math["id"],
            "maxScore": 10.0,
            "weight": 1.0,
            "dueDate": "2026-04-15",
        },
        existing_activities or [],
    )
    act_sci = ensure_activity(
        token,
        {
            "title": "Feira de Ciências",
            "description": "Experimento e relatório",
            "type": "PROJECT",
            "status": "PUBLISHED",
            "classroomId": classroom["id"],
            "subjectId": science["id"],
            "academicPeriodId": period["id"],
            "teachingAssignmentId": assign_sci["id"],
            "maxScore": 10.0,
            "weight": 1.0,
            "dueDate": "2026-05-10",
        },
        existing_activities or [],
    )

    print("4/5 Configurando política de avaliação e notas sintéticas em grade-service...")
    _, existing_policies = api("GET", f"{GRADE_URL}/grading-policies", token=token)
    ensure_policy(
        token,
        {
            "code": "POL-2026-DEMO",
            "name": "Política Escolar 2026 (Média Ponderada)",
            "academicPeriodId": period["id"],
            "passingScore": 6.0,
            "averageStrategy": "WEIGHTED_AVERAGE",
            "recoveryStrategy": "REPLACE_IF_HIGHER",
            "roundingScale": 2,
            "roundingStrategy": "HALF_UP",
            "missingGradeAsZero": False,
        },
        existing_policies or [],
    )

    # Lucas (student@edutrack.local, dependente #1): recuperação em Matemática, aprovado em Ciências
    ensure_grade(token, lucas["id"], act_exam["id"], 4.5, "PUBLISHED", "Seed sintético")
    ensure_grade(token, lucas["id"], act_work["id"], 5.5, "PUBLISHED", "Seed sintético")
    ensure_grade(token, lucas["id"], act_sci["id"], 8.5, "PUBLISHED", "Seed sintético")

    # Sofia (dependente #2): aprovada em Matemática, nota 0,0 explícita em Ciências
    ensure_grade(token, sofia["id"], act_exam["id"], 9.0, "PUBLISHED", "Seed sintético")
    ensure_grade(token, sofia["id"], act_work["id"], 8.0, "PUBLISHED", "Seed sintético")
    ensure_grade(token, sofia["id"], act_sci["id"], 0.0, "PUBLISHED", "Seed sintético (zero explícito)")

    # Davi: 1 nota lançada + 1 pendente (null) para demonstrar resultado provisório no perfil Professor
    ensure_grade(token, davi["id"], act_exam["id"], 7.5, "PUBLISHED", "Seed sintético")
    ensure_grade(token, davi["id"], act_work["id"], None, "DRAFT", "Nota ainda pendente")

    print("5/5 Dados sintéticos prontos!")
    print("\nResumo das contas sintéticas vinculadas para testar no Boletim+ Mobile (http://localhost:8088):")
    print(f"  - Estudante   : student@edutrack.local  / Student123!  (Lucas Almeida, id={lucas['id']})")
    print(f"  - Responsável : guardian@edutrack.local / Guardian123! (Maria Almeida -> Lucas + Sofia)")
    print(f"  - Professor   : teacher@edutrack.local  / Teacher123!  (Prof. Helena Costa -> 8º A Matemática & Ciências)")
    print("  - Gestor (Web): manager@edutrack.local  / Manager123!  (EduTrack Web http://localhost:5173)")


if __name__ == "__main__":
    main()
