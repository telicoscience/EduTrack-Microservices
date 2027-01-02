import { useFonts } from "expo-font";
import { DMSans_400Regular } from "@expo-google-fonts/dm-sans/400Regular";
import { DMSans_700Bold } from "@expo-google-fonts/dm-sans/700Bold";
import { SpaceGrotesk_700Bold } from "@expo-google-fonts/space-grotesk/700Bold";
import React, { useState } from "react";
import { ScrollView, StyleSheet, Text, View } from "react-native";
import { SafeAreaProvider, SafeAreaView } from "react-native-safe-area-context";
import { StatusBar } from "expo-status-bar";
import { AuthProvider, useAuth } from "./src/context/AuthContext";
import { I18nProvider, useI18n } from "./src/i18n/I18nContext";
import { BoletimHeader } from "./src/components/BoletimHeader";
import { Banner, FooterNote, PrimaryButton } from "./src/components/UiPrimitives";
import { LoginScreen } from "./src/screens/LoginScreen";
import { StudentSubjectsScreen } from "./src/screens/StudentSubjectsScreen";
import { SubjectReportDetailScreen } from "./src/screens/SubjectReportDetailScreen";
import { GuardianDependentsScreen } from "./src/screens/GuardianDependentsScreen";
import { GuardianReportScreen } from "./src/screens/GuardianReportScreen";
import { FamilyCommunicationsScreen } from "./src/screens/FamilyCommunicationsScreen";
import { TeacherClassesScreen } from "./src/screens/TeacherClassesScreen";
import { TeacherAttendanceScreen } from "./src/screens/TeacherAttendanceScreen";
import { TeacherGradesScreen } from "./src/screens/TeacherGradesScreen";
import { TeacherPerformanceScreen } from "./src/screens/TeacherPerformanceScreen";
import { COLORS, SPACING } from "./src/theme/tokens";

function ManagerNoticeScreen({ user, onSignOut }) {
  const { t } = useI18n();
  return (
    <View style={styles.container}>
      <BoletimHeader role="MANAGER" onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.managerContent}>
        <Text style={styles.title} accessibilityRole="header">
          {t("auth.managerTitle")}
        </Text>
        <Text style={styles.subtitle}>
          {user.fullName} ({user.email})
        </Text>
        <Banner
          title={t("auth.managerBannerTitle")}
          message={t("auth.managerBannerBody")}
          tone="info"
        />
        <PrimaryButton label={t("auth.switchAccount")} onPress={onSignOut} />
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
    if (route.name === "FAMILY_COMMS") {
      return (
        <FamilyCommunicationsScreen
          role="GUARDIAN"
          onBack={() => setRoute({ name: "HOME", params: null })}
          onSignOut={handleSignOut}
        />
      );
    }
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
        onOpenCommunications={() => setRoute({ name: "FAMILY_COMMS", params: null })}
        onSignOut={handleSignOut}
      />
    );
  }

  if (user.role === "TEACHER") {
    if (route.name === "TEACHER_ATTENDANCE" && route.params?.assignment) {
      return (
        <TeacherAttendanceScreen
          assignment={route.params.assignment}
          onBack={() => setRoute({ name: "HOME", params: null })}
          onSignOut={handleSignOut}
        />
      );
    }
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
        onOpenAttendance={(assignment) => setRoute({ name: "TEACHER_ATTENDANCE", params: { assignment } })}
        onOpenGrades={(assignment) => setRoute({ name: "TEACHER_GRADES", params: { assignment } })}
        onOpenPerformance={(assignment) => setRoute({ name: "TEACHER_PERFORMANCE", params: { assignment } })}
        onSignOut={handleSignOut}
      />
    );
  }

  return <ManagerNoticeScreen user={user} onSignOut={handleSignOut} />;
}

export default function App() {
  const [ready, error] = useFonts({ DMSans_400Regular, DMSans_700Bold, SpaceGrotesk_700Bold });
  if (!ready && !error) return null;

  return (
    <SafeAreaProvider>
      <SafeAreaView style={styles.safe} edges={["top", "left", "right", "bottom"]}>
        <StatusBar style="light" backgroundColor={COLORS.headerBg} />
        <I18nProvider>
          <AuthProvider>
            <AuthenticatedApp />
          </AuthProvider>
        </I18nProvider>
      </SafeAreaView>
    </SafeAreaProvider>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: COLORS.headerBg },
  container: { flex: 1, backgroundColor: COLORS.canvasBg },
  managerContent: { padding: SPACING.md, maxWidth: 520, width: "100%", alignSelf: "center" },
  title: { fontSize: 26, fontFamily: "SpaceGrotesk_700Bold", color: COLORS.textPrimary },
  subtitle: { fontFamily: "DMSans_400Regular", fontSize: 14, color: COLORS.textMuted, marginTop: 4, marginBottom: SPACING.md },
});
