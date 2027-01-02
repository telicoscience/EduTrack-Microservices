#!/usr/bin/env python3
"""Automated verification tests for the 100+ synthetic student pilot seeder (Task 34.2 — #121)."""

import importlib.util
import pathlib
import urllib.parse

SCRIPT_PATH = pathlib.Path(__file__).resolve().parent / "seed-demo-data.py"
spec = importlib.util.spec_from_file_location("seed_demo_data", SCRIPT_PATH)
seeder = importlib.util.module_from_spec(spec)
spec.loader.exec_module(seeder)


class InMemoryEduTrackApi:
    """In-memory fake of EduTrack REST services proving 100% double-run idempotency."""

    def __init__(self):
        self.seq = 1
        self.users = []
        self.students = []
        self.guardians = []
        self.relationships = []
        self.classrooms = []
        self.subjects = []
        self.periods = []
        self.teachers = []
        self.assignments = []
        self.enrollments = []
        self.activities = []
        self.policies = []
        self.grades = []
        self.attendance = {}

    def _next_id(self):
        val = self.seq
        self.seq += 1
        return val

    def __call__(self, method, url, body=None, token=None):
        parsed = urllib.parse.urlparse(url)
        path = parsed.path
        qs = urllib.parse.parse_qs(parsed.query)

        if path == "/auth/users" and method == "POST":
            item = dict(body, id=self._next_id())
            self.users.append(item)
            return 201, item
        if path.startswith("/auth/users/") and path.endswith("/link"):
            return 200, {"linked": True}

        if path == "/students" and method == "GET":
            return 200, list(self.students)
        if path == "/students" and method == "POST":
            item = dict(body, id=self._next_id())
            self.students.append(item)
            return 201, item
        if path.startswith("/students/") and method == "PUT":
            sid = int(path.split("/")[-1])
            for s in self.students:
                if s["id"] == sid:
                    s.update(body)
                    return 200, s

        if path == "/guardians" and method == "GET":
            return 200, list(self.guardians)
        if path == "/guardians" and method == "POST":
            item = dict(body, id=self._next_id())
            self.guardians.append(item)
            return 201, item
        if path.startswith("/guardians/") and method == "PUT":
            gid = int(path.split("/")[-1])
            for g in self.guardians:
                if g["id"] == gid:
                    g.update(body)
                    return 200, g

        if path == "/guardian-relationships" and method == "GET":
            gid = int(qs["guardianId"][0]) if "guardianId" in qs else None
            sid = int(qs["studentId"][0]) if "studentId" in qs else None
            status_f = qs["status"][0] if "status" in qs else None
            res = [
                r for r in self.relationships
                if (gid is None or r["guardianId"] == gid)
                and (sid is None or r["studentId"] == sid)
                and (status_f is None or r["status"] == status_f)
            ]
            return 200, res
        if path == "/guardian-relationships" and method == "POST":
            item = dict(body, id=self._next_id(), status="ACTIVE")
            self.relationships.append(item)
            return 201, item
        if path.startswith("/guardian-relationships/") and path.endswith("/revoke"):
            rid = int(path.split("/")[2])
            for r in self.relationships:
                if r["id"] == rid:
                    r["status"] = "REVOKED"
                    return 200, r

        if path == "/classrooms" and method == "GET":
            return 200, list(self.classrooms)
        if path == "/classrooms" and method == "POST":
            item = dict(body, id=self._next_id())
            self.classrooms.append(item)
            return 201, item

        if path == "/subjects" and method == "GET":
            return 200, list(self.subjects)
        if path == "/subjects" and method == "POST":
            item = dict(body, id=self._next_id())
            self.subjects.append(item)
            return 201, item

        if path == "/academic-periods" and method == "GET":
            return 200, list(self.periods)
        if path == "/academic-periods" and method == "POST":
            item = dict(body, id=self._next_id(), status="PLANNED")
            self.periods.append(item)
            return 201, item
        if path.startswith("/academic-periods/") and path.endswith("/status"):
            pid = int(path.split("/")[2])
            for p in self.periods:
                if p["id"] == pid:
                    p["status"] = body["status"]
                    return 200, p

        if path == "/teachers" and method == "GET":
            return 200, list(self.teachers)
        if path == "/teachers" and method == "POST":
            item = dict(body, id=self._next_id())
            self.teachers.append(item)
            return 201, item
        if path.startswith("/teachers/") and method == "PUT":
            tid = int(path.split("/")[-1])
            for t in self.teachers:
                if t["id"] == tid:
                    t.update(body)
                    return 200, t

        if path == "/teaching-assignments" and method == "GET":
            res = [
                a for a in self.assignments
                if a["teacherId"] == int(qs["teacherId"][0])
                and a["classroomId"] == int(qs["classroomId"][0])
                and a["subjectId"] == int(qs["subjectId"][0])
                and a["academicPeriodId"] == int(qs["academicPeriodId"][0])
            ]
            return 200, res
        if path == "/teaching-assignments" and method == "POST":
            item = dict(body, id=self._next_id(), status="ACTIVE")
            self.assignments.append(item)
            return 201, item

        if path == "/enrollments" and method == "GET":
            res = [
                e for e in self.enrollments
                if e["studentId"] == int(qs["studentId"][0])
                and e["academicPeriodId"] == int(qs["academicPeriodId"][0])
            ]
            return 200, res
        if path == "/enrollments" and method == "POST":
            item = dict(body, id=self._next_id(), status="ACTIVE")
            self.enrollments.append(item)
            return 201, item

        if path == "/activities" and method == "GET":
            cid = int(qs["classroomId"][0]) if "classroomId" in qs else None
            return 200, [a for a in self.activities if cid is None or a["classroomId"] == cid]
        if path == "/activities" and method == "POST":
            item = dict(body, id=self._next_id())
            self.activities.append(item)
            return 201, item

        if path == "/grading-policies" and method == "GET":
            return 200, list(self.policies)
        if path == "/grading-policies" and method == "POST":
            item = dict(body, id=self._next_id())
            self.policies.append(item)
            return 201, item

        if path == "/grades" and method == "GET":
            sid = int(qs["studentId"][0])
            aid = int(qs["activityId"][0])
            return 200, [g for g in self.grades if g["studentId"] == sid and g["activityId"] == aid]
        if path == "/grades" and method == "POST":
            item = dict(body, id=self._next_id())
            self.grades.append(item)
            return 201, item

        if path.startswith("/attendance/assignments/") and path.endswith("/daily") and method == "PUT":
            aid = int(path.split("/")[3])
            self.attendance[(aid, body["attendanceDate"])] = body
            return 200, {"saved": True}

        raise AssertionError(f"Unexpected mock call: {method} {url}")


def test_pilot_seeder_idempotency():
    bp = seeder.build_pilot_blueprint()
    assert len(bp["students"]) == 104, f"Expected >=100 synthetic students, got {len(bp['students'])}"
    assert len(bp["teachers"]) == 5
    assert len(bp["classrooms"]) == 4
    assert all(s["cpf"].startswith("000000") for s in bp["students"]), "All CPFs must be clearly synthetic"
    assert all(t["email"].endswith("@pilot.edutrack.local") for t in bp["teachers"])

    fake_api = InMemoryEduTrackApi()
    seeder.api = fake_api
    users_by_email = {}

    first = seeder.seed_pilot_profile("mock-jwt", users_by_email)
    counts_after_first = (
        len(fake_api.students),
        len(fake_api.guardians),
        len(fake_api.relationships),
        len(fake_api.classrooms),
        len(fake_api.teachers),
        len(fake_api.enrollments),
        len(fake_api.grades),
        len(fake_api.attendance),
    )

    second = seeder.seed_pilot_profile("mock-jwt", users_by_email)
    counts_after_second = (
        len(fake_api.students),
        len(fake_api.guardians),
        len(fake_api.relationships),
        len(fake_api.classrooms),
        len(fake_api.teachers),
        len(fake_api.enrollments),
        len(fake_api.grades),
        len(fake_api.attendance),
    )

    assert first == second
    assert counts_after_first == counts_after_second, f"Not idempotent: {counts_after_first} vs {counts_after_second}"
    assert fake_api.students and len(fake_api.students) == 104
    assert any(r["status"] == "REVOKED" for r in fake_api.relationships)
    assert any(g.get("excused") for g in fake_api.grades)
    assert any(g.get("score") == 0.0 for g in fake_api.grades)
    assert any(g.get("status") == "DRAFT" for g in fake_api.grades)
    print(f"OK: pilot seeder 100% idempotent on double run -> counts={counts_after_second}")


def test_network_seeder_idempotency():
    bp = seeder.build_network_blueprint()
    assert len(bp["schools"]) == 3
    assert len(bp["students"]) == 36
    assert len(bp["teachers"]) == 6
    assert all(s["cpf"].startswith("000009") for s in bp["students"])

    fake_api = InMemoryEduTrackApi()
    seeder.api = fake_api
    users_by_email = {}
    first = seeder.seed_network_profile("mock-jwt", users_by_email)
    c1 = (len(fake_api.students), len(fake_api.classrooms), len(fake_api.teachers), len(fake_api.enrollments))
    second = seeder.seed_network_profile("mock-jwt", users_by_email)
    c2 = (len(fake_api.students), len(fake_api.classrooms), len(fake_api.teachers), len(fake_api.enrollments))
    assert first == second and c1 == c2 and c1 == (36, 6, 6, 36)
    print(f"OK: network seeder 100% idempotent across 3 synthetic schools -> counts={c2}")


if __name__ == "__main__":
    test_pilot_seeder_idempotency()
    test_network_seeder_idempotency()
