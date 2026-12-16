"""Run against disposable local databases with the student academic-demo profile."""
import json
import unittest
from concurrent.futures import ThreadPoolExecutor
from urllib.error import HTTPError
from urllib.request import ProxyHandler, Request, build_opener
from uuid import uuid4

STUDENTS = "http://localhost:8081"
CLASSES = "http://localhost:8082"


def call(method, url, body=None, expected=200):
    data = None if body is None else json.dumps(body).encode()
    request = Request(url, data=data, method=method, headers={"Content-Type": "application/json"})
    try:
        response = build_opener(ProxyHandler({})).open(request, timeout=10)
    except HTTPError as error:
        response = error
    with response:
        raw = response.read()
        if expected is None:
            return response.status
        if response.status != expected:
            raise AssertionError(f"{method} {url} expected {expected}, got {response.status} {raw!r}")
        return json.loads(raw) if raw else None


def student():
    return call("POST", STUDENTS + "/students", {"name": "Demo " + uuid4().hex[:8]})["id"]


def classroom(capacity=2):
    data = dict(name="Demo " + uuid4().hex[:8], grade="6th", shift="Morning", schoolYear=2026, capacity=capacity)
    return CLASSES + "/classrooms/" + str(call("POST", CLASSES + "/classrooms", data)["id"])


def period(year=2026):
    return dict(schoolYear=year, name="Term " + uuid4().hex[:8],
                startsOn=f"{year}-02-10", endsOn=f"{year}-04-30")


class AcademicApi(unittest.TestCase):
    def test_assignments_require_valid_context(self):
        url = classroom() + "/assignments"
        code = uuid4().hex[:8]
        subject = call("POST", CLASSES + "/subjects", dict(code=code, name="Mathematics"), 201)
        self.assertEqual(subject["code"], code.upper())
        call("POST", CLASSES + "/subjects", dict(code=code.upper(), name="Duplicate"), 409)
        term = call("POST", CLASSES + "/academic-periods", period(), 201)
        other = call("POST", CLASSES + "/academic-periods", period(2027), 201)
        self.assertIn(term, call("GET", CLASSES + "/academic-periods?schoolYear=2026"))
        payload = dict(teacherId=12, subjectId=subject["id"], periodId=term["id"])
        call("POST", url, dict(payload, teacherId=0), 400)
        call("POST", url, dict(payload, subjectId=99999999999), 404)
        call("POST", url, dict(payload, periodId=other["id"]), 409)
        result = call("POST", url, payload, 201)
        call("POST", url, payload, 409)
        self.assertEqual(call("GET", url), [result])

    def test_invalid_period_and_empty_subject(self):
        call("POST", CLASSES + "/academic-periods", dict(period(), endsOn="2026-01-01"), 400)
        call("POST", CLASSES + "/subjects", dict(name=" ", code="X"), 400)

    def test_directory_only_includes_roster_fields(self):
        sid = student()
        rows = call("GET", STUDENTS + "/students/directory")
        entry = next(row for row in rows if row["id"] == sid)
        self.assertEqual(set(entry), {"id", "name", "registration"})

    def test_missing_student_is_not_enrolled(self):
        url = classroom() + "/students"
        call("POST", url + "/99999999999", expected=404)
        self.assertEqual(call("GET", url), [])

    def test_history_and_reenrollment(self):
        url = classroom() + "/students"
        member = url + "/" + str(student())
        first = call("POST", member + "?enrolledOn=2026-02-10", expected=201)
        call("POST", member, expected=409)
        call("DELETE", member + "?endedOn=2026-01-01", expected=400)
        call("DELETE", member + "?endedOn=2026-04-01", expected=204)
        self.assertEqual(call("GET", url), [])
        call("POST", member + "?enrolledOn=2026-03-01", expected=409)
        second = call("POST", member + "?enrolledOn=2026-04-10", expected=201)
        self.assertEqual(call("GET", url + "?history=true"), [dict(first, endedOn="2026-04-01"), second])
        self.assertEqual(call("GET", url), [second])

    def test_last_seat_is_serialized(self):
        url = classroom(1) + "/students"
        members = [url + "/" + str(student()) for _ in range(2)]
        with ThreadPoolExecutor(max_workers=2) as pool:
            statuses = list(pool.map(lambda path: call("POST", path, expected=None), members))
        self.assertEqual(sorted(statuses), [201, 409])
        self.assertEqual(len(call("GET", url)), 1)

    def test_linked_records_are_protected(self):
        url = classroom()
        ids = [student(), student()]
        for sid in ids:
            call("POST", f"{url}/students/{sid}", expected=201)
        call("DELETE", url, expected=409)
        call("PUT", url, dict(name="A", capacity=1, schoolYear=2026), 409)
        call("PUT", url, dict(name="A", capacity=2, schoolYear=2027), 409)
        call("DELETE", f"{STUDENTS}/students/{ids[0]}", expected=409)

    def test_guardian_scope_and_revocation(self):
        sid, other = student(), student()
        base = STUDENTS + "/demo/guardians/57/students/"
        url = base + str(sid)
        read = "/access?action=READ_PUBLISHED_REPORT"
        self.assertFalse(call("GET", url + read))
        call("PUT", url, expected=204)
        call("PUT", url, expected=204)
        self.assertTrue(call("GET", url + read))
        self.assertFalse(call("GET", base + str(other) + read))
        self.assertFalse(call("GET", url.replace("/57/", "/58/") + read))
        for action in ["READ_DRAFT", "EDIT_GRADES", "MANAGE_LINKS"]:
            self.assertFalse(call("GET", url + "/access?action=" + action))
        call("DELETE", f"{STUDENTS}/students/{sid}", expected=409)
        call("DELETE", url, expected=204)
        self.assertFalse(call("GET", url + read))
        call("DELETE", f"{STUDENTS}/students/{sid}")


if __name__ == "__main__":
    unittest.main(verbosity=2)
