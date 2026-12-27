export const WORKSPACE_MODULES = [
  { id: "grades", label: "Grades" },
  { id: "roster", label: "Roster" },
  { id: "attendance", label: "Attendance" },
  { id: "journal", label: "Lesson Journal" },
  { id: "plans", label: "Teaching Plans" },
  { id: "activities", label: "Activities" },
  { id: "closure", label: "Diary Closure" },
  { id: "reports", label: "Reports" },
  { id: "analytics", label: "Analytics" },
];

export function formatAssignmentContext(assignment, lookups = {}) {
  if (!assignment) {
    return {
      assignmentId: null,
      schoolLabel: "—",
      classLabel: "—",
      subjectLabel: "—",
      periodLabel: "—",
      shiftLabel: "—",
      yearLabel: "—",
      optionLabel: "No active class",
    };
  }

  const cls = lookups.classrooms?.[assignment.classroomId];
  const subj = lookups.subjects?.[assignment.subjectId];
  const period = lookups.periods?.[assignment.academicPeriodId];

  const schoolLabel = cls?.schoolCode ? `School ${cls.schoolCode}` : "Shared school";
  const yearLabel = cls?.schoolYear != null ? String(cls.schoolYear) : period?.schoolYear != null ? String(period.schoolYear) : "—";
  const shiftLabel = cls?.shift || "—";
  const className = cls ? `${cls.grade} ${cls.name}`.trim() : `Classroom #${assignment.classroomId}`;
  const classLabel = cls ? `${className} · ${shiftLabel} (${yearLabel})` : className;
  const subjectLabel = subj ? `${subj.name} (${subj.code})` : `Subject #${assignment.subjectId}`;
  const periodLabel = period ? `${period.name} (${period.code})` : `Period #${assignment.academicPeriodId}`;

  return {
    assignmentId: assignment.id,
    schoolLabel,
    classLabel,
    subjectLabel,
    periodLabel,
    shiftLabel,
    yearLabel,
    optionLabel: `${schoolLabel} · ${className} (${shiftLabel}, ${yearLabel}) — ${subjectLabel} · ${periodLabel}`,
  };
}

export function createInitialWorkspaceState(initialAssignmentId = null, initialModule = "grades") {
  const validModule = WORKSPACE_MODULES.some((m) => m.id === initialModule) ? initialModule : "grades";
  return {
    activeAssignmentId: initialAssignmentId ? Number(initialAssignmentId) : null,
    activeModule: validModule,
    requestToken: 0,
    loading: false,
    error: "",
    roster: null,
    activities: null,
    grades: null,
    analytics: null,
    isDirty: false,
    pendingSwitchAssignmentId: null,
  };
}

function applyClassSwitch(state, targetAssignmentId) {
  return {
    ...state,
    activeAssignmentId: targetAssignmentId ? Number(targetAssignmentId) : null,
    requestToken: state.requestToken + 1,
    loading: Boolean(targetAssignmentId),
    error: "",
    // Synchronously clear all previous class data so stale rows never render under the new class
    roster: null,
    activities: null,
    grades: null,
    analytics: null,
    isDirty: false,
    pendingSwitchAssignmentId: null,
  };
}

export function teacherWorkspaceReducer(state, action) {
  switch (action.type) {
    case "REQUEST_SWITCH_CLASS": {
      const nextId = action.assignmentId ? Number(action.assignmentId) : null;
      if (nextId === state.activeAssignmentId) {
        return state;
      }
      if (state.isDirty) {
        return {
          ...state,
          pendingSwitchAssignmentId: nextId,
        };
      }
      return applyClassSwitch(state, nextId);
    }

    case "CONFIRM_DISCARD_AND_SWITCH": {
      if (state.pendingSwitchAssignmentId == null) {
        return state;
      }
      return applyClassSwitch(state, state.pendingSwitchAssignmentId);
    }

    case "CANCEL_SWITCH": {
      return {
        ...state,
        pendingSwitchAssignmentId: null,
      };
    }

    case "SET_MODULE": {
      const valid = WORKSPACE_MODULES.some((m) => m.id === action.module);
      if (!valid || action.module === state.activeModule) {
        return state;
      }
      return {
        ...state,
        activeModule: action.module,
      };
    }

    case "START_REFRESH": {
      return {
        ...state,
        requestToken: state.requestToken + 1,
        loading: Boolean(state.activeAssignmentId),
        error: "",
      };
    }

    case "LOAD_SUCCESS": {
      if (
        action.requestToken !== state.requestToken ||
        Number(action.assignmentId) !== state.activeAssignmentId
      ) {
        // Ignore stale or out-of-order response from a previously active class
        return state;
      }
      return {
        ...state,
        loading: false,
        error: "",
        roster: action.payload.roster ?? [],
        activities: action.payload.activities ?? [],
        grades: action.payload.grades ?? [],
        analytics: action.payload.analytics ?? null,
      };
    }

    case "LOAD_ERROR": {
      if (
        action.requestToken !== state.requestToken ||
        Number(action.assignmentId) !== state.activeAssignmentId
      ) {
        return state;
      }
      return {
        ...state,
        loading: false,
        error: action.error || "Could not load class data.",
      };
    }

    case "SET_DIRTY": {
      return {
        ...state,
        isDirty: Boolean(action.dirty),
      };
    }

    case "UPSERT_GRADE": {
      if (!action.grade || Number(action.assignmentId) !== state.activeAssignmentId) {
        return state;
      }
      const existingList = state.grades ?? [];
      const index = existingList.findIndex(
        (g) =>
          (action.grade.id != null && g.id === action.grade.id) ||
          (g.studentId === action.grade.studentId && g.activityId === action.grade.activityId)
      );
      const nextGrades =
        index >= 0
          ? existingList.map((g, i) => (i === index ? { ...g, ...action.grade } : g))
          : [...existingList, action.grade];
      return {
        ...state,
        grades: nextGrades,
      };
    }

    default:
      return state;
  }
}
