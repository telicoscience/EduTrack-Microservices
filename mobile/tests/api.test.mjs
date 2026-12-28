import test from "node:test";
import assert from "node:assert/strict";
import { getServiceUrls, setApiHost, setGatewayUrl } from "../src/api/config.js";
import {
  clearAuthSession,
  getMyActiveDependents,
  getMyStudentProfile,
  getMyTeachingAssignments,
  getStudentReportCard,
  login,
  logout,
  recordGrade,
  recordGradesBatch,
} from "../src/api/boletimApi.js";

test("setApiHost configures URLs for Android Emulator and physical devices", () => {
  setApiHost("http://10.0.2.2/");
  const urls = getServiceUrls();
  assert.equal(urls.identityUrl, "http://10.0.2.2:8085");
  assert.equal(urls.studentUrl, "http://10.0.2.2:8081");
  assert.equal(urls.classroomUrl, "http://10.0.2.2:8082");
  assert.equal(urls.activityUrl, "http://10.0.2.2:8083");
  assert.equal(urls.gradeUrl, "http://10.0.2.2:8084");
  setApiHost("localhost");
});

test("login stores JWT and attaches Bearer header across domain services until logout", async (t) => {
  setApiHost("localhost");
  clearAuthSession();

  const fetchMock = t.mock.method(globalThis, "fetch", async (url) => {
    if (url.endsWith("/auth/login")) {
      return Response.json({
        accessToken: "mobile-jwt-123",
        tokenType: "Bearer",
        user: { id: 3, email: "student@edutrack.local", fullName: "Lucas", role: "STUDENT" },
      });
    }
    if (url.endsWith("/students/me")) {
      return Response.json({ id: 10, name: "Lucas", cpf: "***.***.***-01" });
    }
    if (url.includes("/report-cards/student/10")) {
      return Response.json({ studentId: 10, publishedOnly: true, subjects: [] });
    }
    return Response.json([]);
  });

  await login("student@edutrack.local", "Student123!");
  const me = await getMyStudentProfile();
  assert.equal(me.id, 10);
  await getStudentReportCard(10, { publishedOnly: true });
  await getMyActiveDependents();
  await getMyTeachingAssignments();

  assert.equal(fetchMock.mock.calls[0].arguments[1].headers.Authorization, undefined);
  assert.equal(fetchMock.mock.calls[1].arguments[1].headers.Authorization, "Bearer mobile-jwt-123");
  assert.equal(
    fetchMock.mock.calls[2].arguments[0],
    "http://localhost:8084/report-cards/student/10?publishedOnly=true"
  );
  assert.equal(fetchMock.mock.calls[3].arguments[0], "http://localhost:8081/guardians/me/students");
  assert.equal(fetchMock.mock.calls[4].arguments[0], "http://localhost:8082/teachers/me/assignments");

  logout();
  await getMyStudentProfile();
  assert.equal(fetchMock.mock.calls[5].arguments[1].headers.Authorization, undefined);
});

test("maps 401, 403, 409, 503 and network errors into clear ApiError statuses", async (t) => {
  setApiHost("localhost");
  const fetchMock = t.mock.method(globalThis, "fetch", async () =>
    Response.json({ message: "Credenciais inválidas" }, { status: 401 })
  );
  await assert.rejects(
    login("wrong@edutrack.local", "bad"),
    (err) => err.status === 401 && /Credenciais inválidas/.test(err.message)
  );

  fetchMock.mock.mockImplementation(async () =>
    Response.json({ message: "Vínculo revogado" }, { status: 403 })
  );
  await assert.rejects(
    getStudentReportCard(99),
    (err) => err.status === 403 && /Vínculo revogado/.test(err.message)
  );

  fetchMock.mock.mockImplementation(async () =>
    Response.json({ message: "Versão desatualizada" }, { status: 409 })
  );
  await assert.rejects(
    recordGrade({ studentId: 1, activityId: 2, score: 8 }),
    (err) => err.status === 409
  );

  fetchMock.mock.mockImplementation(async () =>
    Response.json({ message: "Serviço indisponível" }, { status: 503 })
  );
  await assert.rejects(getMyStudentProfile(), (err) => err.status === 503);

  fetchMock.mock.mockImplementation(async () => {
    throw new TypeError("Failed to fetch");
  });
  await assert.rejects(
    getMyStudentProfile(),
    (err) => err.code === "NETWORK_ERROR" && /Could not connect/.test(err.message)
  );
});


test("setGatewayUrl routes all mobile service URLs through unified API Gateway", () => {
  setGatewayUrl("https://edutrack.example/api/");
  const urls = getServiceUrls();
  assert.equal(urls.gatewayUrl, "https://edutrack.example");
  assert.equal(urls.identityUrl, "https://edutrack.example/api");
  assert.equal(urls.studentUrl, "https://edutrack.example/api");
  assert.equal(urls.gradeUrl, "https://edutrack.example/api");
  assert.equal(urls.notificationUrl, "https://edutrack.example/api");
  setGatewayUrl("");
});

test("recordGrade sends Idempotency-Key header and recordGradesBatch posts to /grades/batch", async (t) => {
  setApiHost("localhost");
  const fetchMock = t.mock.method(globalThis, "fetch", async () =>
    Response.json({ savedCount: 1, failedCount: 0, saved: [], failed: [] })
  );

  await recordGrade({ studentId: 1, activityId: 2, score: null, excused: true }, { idempotencyKey: "mob-1-2" });
  assert.equal(fetchMock.mock.calls[0].arguments[1].headers["Idempotency-Key"], "mob-1-2");

  await recordGradesBatch([{ studentId: 1, activityId: 2, score: 8.5 }]);
  assert.equal(fetchMock.mock.calls[1].arguments[0], "http://localhost:8084/grades/batch");
  assert.equal(fetchMock.mock.calls[1].arguments[1].method, "POST");
});
