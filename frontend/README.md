# EduTrack Web

React, Vite and React Router client for the student and classroom services. Use synthetic data only. The development APIs have no authentication.

## Local setup

Start PostgreSQL and both Spring services as described in the [project README](../README.md#running-the-project). From this directory, use Node 22.13+ or Node 24.

```sh
npm ci
npm run dev -- --strictPort
```

Open [localhost:5173](http://localhost:5173). Both Spring controllers allow this specific web origin for local development.

## Configuration

The defaults work with the local services. To change a service base URL, set the corresponding variable in `frontend/.env.local` and restart Vite. Do not include the resource path or any secrets.

```dotenv
VITE_STUDENT_API_URL=http://localhost:8081
VITE_CLASSROOM_API_URL=http://localhost:8082
```

`src/api/client.js` handles transport, empty DELETE responses and HTTP errors. The resource modules define endpoints. The forms submit the full writable profile on PUT, with blank optional fields sent as null. The service checks use collection reads, so they indicate whether the client can currently load data.

## Routes

| Path | Task |
| --- | --- |
| `/`, `/api-status` | View counts and check each API |
| `/students`, `/students/search`, `/students/:id` | List, delete, search and inspect students |
| `/students/new`, `/students/:id/edit` | Create or edit a student |
| `/classrooms` | List, edit or delete classrooms |
| `/classrooms/:id` | [Manage enrollment, subjects, periods and teaching assignments](../docs/academic-domain.md) |
| `/classrooms/new`, `/classrooms/:id/edit` | Create or edit a classroom |

## Verification

```sh
npm run lint
npm test
npm run build
```

The API client tests stub HTTP. For browser tests, use **disposable local databases** and run both services and the Vite dev server on their default ports. In a second terminal in this directory, run the following commands.

```sh
npx playwright install chromium
npm run test:e2e
```

Alternatively, set `CHROMIUM_PATH` to an installed Chromium executable. Each scenario creates, edits, reloads and deletes a uniquely named demo record. An interrupted run may leave demo records in the test databases.

Run `npm run test:academic` on a disposable instance to test teaching assignments and withdrawal. This scenario retains enrollment history.

## Author

Télico Oliveira
