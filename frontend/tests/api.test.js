import test from "node:test";
import assert from "node:assert/strict";
import { createStudent, deleteStudent, getStudentById, searchStudentsByName } from "../src/api/StudentsApi.js";
import { updateClassroom, deleteClassroom } from "../src/api/ClassroomsApi.js";

test("search encodes accents and query delimiters", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json([]));
  assert.deepEqual(await searchStudentsByName("João & Ana+"), []);
  assert.equal(fetch.mock.calls[0].arguments[0], "http://localhost:8081/students/search?name=Jo%C3%A3o%20%26%20Ana%2B");
});

test("classroom updates send numeric fields as JSON to port 8082", async t => {
  const data = { name: "B", capacity: 28, schoolYear: 2026 };
  const fetch = t.mock.method(globalThis, "fetch", async () => Response.json(data));
  assert.deepEqual(await updateClassroom(4, data), data);
  const [url, options] = fetch.mock.calls[0].arguments;
  assert.equal(url, "http://localhost:8082/classrooms/4");
  assert.equal(options.method, "PUT");
  assert.equal(options.headers["Content-Type"], "application/json");
  assert.deepEqual(JSON.parse(options.body), data);
});

test("both empty 200 and 204 delete responses succeed", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async url =>
    new Response(null, { status: url.includes("/students") ? 200 : 204 }));
  await deleteStudent(1);
  await deleteClassroom(2);
  assert.deepEqual(fetch.mock.calls.map(call => call.arguments[1].method), ["DELETE", "DELETE"]);
});

test("validation messages identify the field", async t => {
  t.mock.method(globalThis, "fetch", async () =>
    Response.json({ fields: { name: "must not be blank" } }, { status: 400 }));
  await assert.rejects(createStudent({ name: " " }), /name must not be blank/);
});

test("a missing student is distinct from an unavailable server", async t => {
  const fetch = t.mock.method(globalThis, "fetch", async () =>
    Response.json({ message: "Student not found with id: 3" }, { status: 404 }));
  await assert.rejects(getStudentById(3), /Student not found/);
  fetch.mock.mockImplementation(async () => new Response("Bad Gateway", { status: 502 }));
  await assert.rejects(getStudentById(3), /HTTP 502/);
  fetch.mock.mockImplementation(async () => { throw new TypeError("Network error"); });
  await assert.rejects(getStudentById(3), /Could not reach/);
});
