# Boletim+ Mobile (React Native + Expo)

Boletim+ Mobile is the authenticated mobile companion for **EduTrack Microservices** (Sprint 10), implementing the IHC prototypes for **Estudante**, **Responsável**, and **Professor** on top of the Spring Boot microservices (`:8081`–`:8085`).

## Running Locally

1. Start the 5 databases and 5 Spring Boot microservices from the repository root (see root `README.md`).
2. Populate synthetic demo data (students, guardian with 2 dependents, teacher assignments, enrollments, activities and grades) so every mobile role screen has data immediately:

```bash
python3 scripts/seed-demo-data.py
```

3. Install dependencies and run Boletim+ Mobile:

```bash
cd mobile
npm ci
npm run web      # Opens Expo Web at http://localhost:8088
```

Or run on mobile/emulator:

```bash
# Android Emulator (maps host localhost -> 10.0.2.2)
EXPO_PUBLIC_API_HOST=10.0.2.2 npm run android

# Expo Go on a physical phone on the same Wi-Fi network
EXPO_PUBLIC_API_HOST=<YOUR_LAN_IP> npm start
```

> You can also change the API host directly on the **Entrar no Boletim+** screen via *Configurar endereço da API*.

## Automated Verification

```bash
cd mobile
npm test          # Unit, API contract, guardian state-hygiene & WCAG contrast tests
npm run export:web # Verifies production Expo Web bundle compilation
```

See [docs/boletim-plus-mobile.md](../docs/boletim-plus-mobile.md) for the complete IHC prototype mapping, synthetic-data walkthrough, and accessibility checklist.
