import test from "node:test";
import assert from "node:assert/strict";
import {
  getNavigationItems,
  getRouteTitle,
  getSafeReturnPath,
  isManagerOnlyPath,
} from "../src/navigation/roleNavigation.js";

test("role navigation separates manager operations from teacher, student and guardian tasks", () => {
  assert.deepEqual(getNavigationItems(null), []);

  const managerLabels = getNavigationItems("MANAGER").map((i) => i.label);
  assert.ok(managerLabels.includes("Dashboard"));
  assert.ok(managerLabels.includes("Students"));
  assert.ok(managerLabels.includes("Classrooms"));
  assert.ok(managerLabels.includes("Teachers"));
  assert.ok(managerLabels.includes("Subjects"));
  assert.ok(managerLabels.includes("Academic Periods"));
  assert.ok(managerLabels.includes("Calendar"));
  assert.ok(managerLabels.includes("API Status"));

  const teacherLabels = getNavigationItems("TEACHER").map((i) => i.label);
  assert.deepEqual(teacherLabels, ["My Classes", "Workspace", "Calendar", "Gradebook", "Analytics"]);

  const studentLabels = getNavigationItems("STUDENT").map((i) => i.label);
  assert.deepEqual(studentLabels, ["My Progress", "Gradebook", "Analytics"]);

  const guardianLabels = getNavigationItems("GUARDIAN").map((i) => i.label);
  assert.deepEqual(guardianLabels, ["My Dependents", "Gradebook", "Analytics"]);
});

test("route titles reflect the active route and role home", () => {
  assert.equal(getRouteTitle("/", null), "Welcome");
  assert.equal(getRouteTitle("/", "MANAGER"), "School Operations Dashboard");
  assert.equal(getRouteTitle("/", "TEACHER"), "My Classes");
  assert.equal(getRouteTitle("/", "STUDENT"), "My Progress");
  assert.equal(getRouteTitle("/", "GUARDIAN"), "My Dependents");
  assert.equal(getRouteTitle("/login", null), "Sign In");
  assert.equal(getRouteTitle("/gradebook", "TEACHER"), "Gradebook & Report Cards");
  assert.equal(getRouteTitle("/calendar", "MANAGER"), "School Calendar & Make-Up Classes");
  assert.equal(getRouteTitle("/classrooms/42", "MANAGER"), "Classroom Details");
  assert.equal(getRouteTitle("/students/7/edit", "MANAGER"), "Edit Student");
});

test("safe return path blocks non-managers from redirecting into manager-only routes", () => {
  assert.equal(isManagerOnlyPath("/teachers/new"), true);
  assert.equal(isManagerOnlyPath("/classrooms/5"), true);
  assert.equal(isManagerOnlyPath("/students/search"), true);
  assert.equal(isManagerOnlyPath("/gradebook"), false);

  assert.equal(getSafeReturnPath("/teachers/new", "MANAGER"), "/teachers/new");
  assert.equal(getSafeReturnPath("/teachers/new", "TEACHER"), "/");
  assert.equal(getSafeReturnPath("/gradebook", "TEACHER"), "/gradebook");
  assert.equal(getSafeReturnPath("/login", "MANAGER"), "/");
  assert.equal(getSafeReturnPath("https://evil.example", "MANAGER"), "/");
});
