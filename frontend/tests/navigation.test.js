import test from "node:test";
import assert from "node:assert/strict";
import {
  getNavigationItems,
  getRouteTitle,
  getSafeReturnPath,
  isManagerOnlyPath,
} from "../src/navigation/roleNavigation.js";

test("role navigation separates manager operations from teacher, student and guardian tasks in pt-BR", () => {
  assert.deepEqual(getNavigationItems(null), []);

  const managerLabels = getNavigationItems("MANAGER").map((i) => i.label);
  assert.ok(managerLabels.includes("Painel"));
  assert.ok(managerLabels.includes("Estudantes"));
  assert.ok(managerLabels.includes("Turmas"));
  assert.ok(managerLabels.includes("Docentes"));
  assert.ok(managerLabels.includes("Disciplinas"));
  assert.ok(managerLabels.includes("Períodos Letivos"));
  assert.ok(managerLabels.includes("Calendário"));
  assert.ok(managerLabels.includes("Status das APIs"));

  const teacherLabels = getNavigationItems("TEACHER").map((i) => i.label);
  assert.deepEqual(teacherLabels, ["Minhas Turmas", "Indicadores", "Calendário", "Boletim"]);

  const studentLabels = getNavigationItems("STUDENT").map((i) => i.label);
  assert.deepEqual(studentLabels, ["Minhas Notas", "Indicadores"]);

  const guardianLabels = getNavigationItems("GUARDIAN").map((i) => i.label);
  assert.deepEqual(guardianLabels, ["Meus Dependentes", "Indicadores"]);
});

test("route titles reflect the active route and role home in pt-BR", () => {
  assert.equal(getRouteTitle("/", null), "Boas-vindas");
  assert.equal(getRouteTitle("/", "MANAGER"), "Painel de Supervisão e Gestão");
  assert.equal(getRouteTitle("/", "TEACHER"), "Minhas Turmas");
  assert.equal(getRouteTitle("/", "STUDENT"), "Minhas Notas");
  assert.equal(getRouteTitle("/", "GUARDIAN"), "Meus Dependentes");
  assert.equal(getRouteTitle("/login", null), "Entrar");
  assert.equal(getRouteTitle("/gradebook", "TEACHER"), "Boletim e Notas");
  assert.equal(getRouteTitle("/calendar", "MANAGER"), "Calendário Escolar e Reposições");
  assert.equal(getRouteTitle("/classrooms/42", "MANAGER"), "Detalhes da Turma");
  assert.equal(getRouteTitle("/students/7/edit", "MANAGER"), "Editar Estudante");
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
