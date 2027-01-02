import React, { useCallback, useEffect, useState } from "react";
import { ScrollView, StyleSheet, Text, TouchableOpacity, View } from "react-native";
import { getCalendarEvents, getNotifications, markNotificationRead } from "../api/boletimApi";
import { BoletimHeader } from "../components/BoletimHeader";
import { Banner, EmptyState, FooterNote, PrimaryButton } from "../components/UiPrimitives";
import {
  buildCalendarEventA11yLabel,
  partitionFamilyNotifications,
  sortCalendarAgenda,
} from "../domain/familyFeedHelpers";
import { COLORS, RADII, SPACING } from "../theme/tokens";

export function FamilyCommunicationsScreen({ role = "GUARDIAN", onBack, onSignOut }) {
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [notifications, setNotifications] = useState([]);
  const [events, setEvents] = useState([]);

  const fetchFeed = useCallback(async () => {
    const [notifs, cal] = await Promise.all([
      getNotifications({}),
      getCalendarEvents({}),
    ]);
    return {
      notifs: Array.isArray(notifs) ? notifs : [],
      cal: Array.isArray(cal) ? cal : [],
    };
  }, []);

  const loadFeed = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const { notifs, cal } = await fetchFeed();
      setNotifications(notifs);
      setEvents(cal);
    } catch (err) {
      setError(err?.message || "Could not load school notices and calendar.");
    } finally {
      setLoading(false);
    }
  }, [fetchFeed]);

  useEffect(() => {
    let active = true;
    fetchFeed()
      .then(({ notifs, cal }) => {
        if (!active) return;
        setNotifications(notifs);
        setEvents(cal);
        setError(null);
        setLoading(false);
      })
      .catch((err) => {
        if (!active) return;
        setError(err?.message || "Could not load school notices and calendar.");
        setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [fetchFeed]);

  async function handleMarkRead(id) {
    try {
      const updated = await markNotificationRead(id);
      setNotifications((prev) => prev.map((n) => (n.id === id ? { ...n, ...updated, read: true } : n)));
    } catch (err) {
      setError(err?.message || "Could not update read receipt.");
    }
  }

  const { announcements, alerts, unreadCount } = partitionFamilyNotifications(notifications);
  const agenda = sortCalendarAgenda(events);

  return (
    <View style={styles.container}>
      <BoletimHeader role={role} onBack={onBack} onSignOut={onSignOut} />
      <ScrollView contentContainerStyle={styles.content}>
        <Text style={styles.heading} accessibilityRole="header">
          Comunicados, Alertas e Agenda Escolar
        </Text>
        <Text style={styles.meta} accessibilityLiveRegion="polite">
          {loading ? "Carregando..." : `${unreadCount} não lido(s) · ${agenda.length} evento(s) na agenda`}
        </Text>

        {error ? <Banner title="Aviso" message={error} tone="error" /> : null}

        <Text style={styles.sectionTitle} accessibilityRole="header">
          Comunicados da Escola ({announcements.length})
        </Text>
        {announcements.length === 0 ? (
          <EmptyState title="Sem comunicados" message="Nenhum comunicado escolar publicado no momento." />
        ) : (
          announcements.map((item) => (
            <View key={item.id} style={styles.card} accessible accessibilityLabel={`${item.title}. ${item.message}`}>
              <Text style={styles.cardTitle}>{item.title}</Text>
              <Text style={styles.cardBody}>{item.message}</Text>
              {!item.read ? (
                <TouchableOpacity
                  style={styles.readBtn}
                  onPress={() => handleMarkRead(item.id)}
                  accessibilityRole="button"
                  accessibilityLabel={`Marcar como lido: ${item.title}`}
                >
                  <Text style={styles.readBtnText}>Confirmar leitura</Text>
                </TouchableOpacity>
              ) : (
                <Text style={styles.readBadge}>Lido</Text>
              )}
            </View>
          ))
        )}

        <Text style={styles.sectionTitle} accessibilityRole="header">
          Alertas de Faltas e Notas Publicadas ({alerts.length})
        </Text>
        {alerts.length === 0 ? (
          <EmptyState title="Sem alertas" message="Nenhuma ausência ou nota publicada recente." />
        ) : (
          alerts.map((item) => (
            <View key={item.id} style={styles.card} accessible accessibilityLabel={`${item.title}. ${item.message}`}>
              <Text style={styles.cardTitle}>{item.title}</Text>
              <Text style={styles.cardBody}>{item.message}</Text>
              {!item.read ? (
                <TouchableOpacity
                  style={styles.readBtn}
                  onPress={() => handleMarkRead(item.id)}
                  accessibilityRole="button"
                  accessibilityLabel={`Confirmar leitura de alerta: ${item.title}`}
                >
                  <Text style={styles.readBtnText}>Marcar como lido</Text>
                </TouchableOpacity>
              ) : (
                <Text style={styles.readBadge}>Lido</Text>
              )}
            </View>
          ))
        )}

        <Text style={styles.sectionTitle} accessibilityRole="header">
          Agenda do Calendário Escolar ({agenda.length})
        </Text>
        {agenda.length === 0 ? (
          <EmptyState title="Agenda vazia" message="Nenhum evento escolar cadastrado para este período." />
        ) : (
          agenda.map((ev) => (
            <View
              key={ev.id}
              style={styles.card}
              accessible
              accessibilityLabel={buildCalendarEventA11yLabel(ev)}
            >
              <Text style={styles.cardTitle}>
                {ev.eventDate} — {ev.title}
              </Text>
              <Text style={styles.cardBody}>{ev.eventType}</Text>
            </View>
          ))
        )}

        <PrimaryButton label="Atualizar" onPress={loadFeed} />
        <FooterNote />
      </ScrollView>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: COLORS.canvasBg },
  content: { padding: SPACING.md, gap: SPACING.sm },
  heading: { fontSize: 22, fontWeight: "700", color: COLORS.textPrimary },
  meta: { fontSize: 13, color: COLORS.textMuted, marginBottom: SPACING.xs },
  sectionTitle: { fontSize: 16, fontWeight: "700", color: COLORS.textPrimary, marginTop: SPACING.md },
  card: {
    backgroundColor: COLORS.cardBg,
    borderRadius: RADII.md,
    borderWidth: 1,
    borderColor: COLORS.cardBorder,
    padding: SPACING.md,
    gap: SPACING.xs,
  },
  cardTitle: { fontSize: 15, fontWeight: "700", color: COLORS.textPrimary },
  cardBody: { fontSize: 14, color: COLORS.textMuted },
  readBtn: {
    alignSelf: "flex-start",
    paddingVertical: 10,
    paddingHorizontal: 14,
    minHeight: 44,
    justifyContent: "center",
    borderRadius: RADII.sm,
    backgroundColor: COLORS.primary,
    marginTop: 4,
  },
  readBtnText: { color: "#FFFFFF", fontWeight: "700", fontSize: 13 },
  readBadge: { fontSize: 12, fontWeight: "700", color: COLORS.successText },
});
