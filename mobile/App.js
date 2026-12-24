import React, { useState } from "react";
import { ScrollView, StyleSheet, Text, View } from "react-native";
import { SafeAreaProvider, SafeAreaView } from "react-native-safe-area-context";
import { StatusBar } from "expo-status-bar";
import { AuthProvider, useAuth } from "./src/context/AuthContext";
import { BoletimHeader } from "./src/components/BoletimHeader";
import { Banner, FooterNote, PrimaryButton } from "./src/components/UiPrimitives";
import { LoginScreen } from "./src/screens/LoginScreen";
import { StudentSubjectsScreen } from "./src/screens/StudentSubjectsScreen";
import { SubjectReportDetailScreen } from "./src/screens/SubjectReportDetailScreen";
import { GuardianDependentsScreen } from "./src/screens/GuardianDependentsScreen";
import { GuardianReportScreen } from "./src/screens/GuardianReportScreen";
import { TeacherClassesScreen } from "./src/screens/TeacherClassesScreen";
import { TeacherGradesScreen } from "./src/screens/TeacherGradesScreen";
import { TeacherPerformanceScreen } from "./src/screens/TeacherPerformanceScreen";
import { COLORS, SPACING } from "./src/theme/tokens";

function ManagerNoticeScreen({ user, onSignOut }) {
  return (
    <View style={styles.container}>
      <BoletimHeader role="MANAGER" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.managerContent}>
        <Text style={styles.title} accessibilityRole="header">
          Painel do Gestor
        </Text>
        <Text style={styles.subtitle}>
          {user.fullName} ({user.email})
        </Text>
        <Banner
          title="Gestão administrativa no EduTrack Web"
          message="O Boletim+ Mobile atende os fluxos móveis de Professor, Estudante e Responsável. Para gerenciar cadastros, matrículas, turmas, vínculos de responsáveis e políticas de avaliação, utilize o EduTrack Web (http://localhost:5173)."
          tone="info"
        />
        <PrimaryButton label="Trocar de conta" onPress={onSignOut} />
        <FooterNote />
      </ScrollView>
    </View>
  );
}

function AuthenticatedApp() {
  const { user, signOut } = useAuth();
  const [route, setRoute] = useState({ name: "HOME", params: null });

  function handleSignOut() {
    setRoute({ name: "HOME", params: null });
    signOut();
  }

  if (!user) {
    return <LoginScreen />;
  }

  if (user.role === "STUDENT") {
    if (route.name === "SUBJECT_DETAIL" && route.params) {
      return (
        <SubjectReportDetailScreen
          role="STUDENT"
          studentName={route.params.studentName}
          periodLabel={route.params.periodLabel}
          subjectName={route.params.subjectName}
          entry={route.params.entry}
          onBack={() => setRoute({ name: "HOME", params: null })}
          onSignOut={handleSignOut}
        />
      );
    }
    return (
      <StudentSubjectsScreen
        onOpenSubject={(params) => setRoute({ name: "SUBJECT_DETAIL", params })}
        onSignOut={handleSignOut}
      />
    );
  }

  if (user.role === "GUARDIAN") {
    if (route.name === "GUARDIAN_SUBJECT_DETAIL" && route.params) {
      return (
        <SubjectReportDetailScreen
          role="GUARDIAN"
          studentName={route.params.studentName}
          periodLabel={route.params.periodLabel}
          subjectName={route.params.subjectName}
          entry={route.params.entry}
          onBack={() =>
            setRoute({
              name: "GUARDIAN_REPORT",
              params: {
                dependent: route.params.returnDependent,
                allDependents: route.params.allDependents,
              },
            })
          }
          onSignOut={handleSignOut}
        />
      );
    }
    if (route.name === "GUARDIAN_REPORT" && route.params?.dependent) {
      return (
        <GuardianReportScreen
          initialDependent={route.params.dependent}
          allDependents={route.params.allDependents}
          onOpenSubject={(detailParams) =>
            setRoute({
              name: "GUARDIAN_SUBJECT_DETAIL",
              params: {
                ...detailParams,
                returnDependent: detailParams.activeDependent || route.params.dependent,
                allDependents: route.params.allDependents,
              },
            })
          }
          onBack={() => setRoute({ name: "HOME", params: null })}
          onSignOut={handleSignOut}
        />
      );
    }
    return (
      <GuardianDependentsScreen
        onSelectDependent={(dependent, allDependents) =>
          setRoute({ name: "GUARDIAN_REPORT", params: { dependent, allDependents } })
        }
        onSignOut={handleSignOut}
      />
    );
  }

  if (user.role === "TEACHER") {
    if (route.name === "TEACHER_GRADES" && route.params?.assignment) {
      return (
        <TeacherGradesScreen
          assignment={route.params.assignment}
          onBack={() => setRoute({ name: "HOME", params: null })}
          onSignOut={handleSignOut}
        />
      );
    }
    if (route.name === "TEACHER_PERFORMANCE" && route.params?.assignment) {
      return (
        <TeacherPerformanceScreen
          assignment={route.params.assignment}
          onBack={() => setRoute({ name: "HOME", params: null })}
          onSignOut={handleSignOut}
        />
      );
    }
    return (
      <TeacherClassesScreen
        onOpenGrades={(assignment) => setRoute({ name: "TEACHER_GRADES", params: { assignment } })}
        onOpenPerformance={(assignment) => setRoute({ name: "TEACHER_PERFORMANCE", params: { assignment } })}
        onSignOut={handleSignOut}
      />
    );
  }

  return <ManagerNoticeScreen user={user} onSignOut={handleSignOut} />;
}

export default function App() {
  return (
    <SafeAreaProvider>
      <SafeAreaView style={styles.safe} edges={["top", "left", "right"]}>
        <StatusBar style="light" backgroundColor={COLORS.headerBg} />
        <AuthProvider>
          <AuthenticatedApp />
        </AuthProvider>
      </SafeAreaView>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: COLORS.headerBg },
  container: { flex: 1, backgroundColor: COLORS.canvasBg },
  managerContent: { padding: SPACING.md, maxWidth: 520, width: "100%", alignSelf: "center" },
  title: { fontSize: 26, fontWeight: "800", color: COLORS.textPrimary },
  subtitle: { fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.md },
});
