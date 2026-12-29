# Smart Exam Seat Finder
**College Examination Seating Management System**

A production-quality Java Full Stack Web Application that eliminates examination hall confusion. Administrators securely upload actual examination seating arrangements (Excel, CSV, PDF, or scanned images), review/edit extracted rows, and confirm imports into MongoDB. Students simply enter their registration number to retrieve their exact examination hall, block, floor, row, seat number, date, day, and timing.

> **Zero Default Data Policy:** This application ships with **no** hardcoded student records, registration numbers, examinations, halls, seats, floors, or blocks, and **no** hardcoded administrator passwords or database credentials.

---

## Table of Contents
1. [Problem Statement & Objectives](#problem-statement--objectives)
2. [Key Features](#key-features)
3. [Technology Stack](#technology-stack)
4. [System & Database Architecture](#system--database-architecture)
5. [Folder Structure](#folder-structure)
6. [Prerequisites](#prerequisites)
7. [Environment Configuration](#environment-configuration)
8. [Running Locally (Windows / Linux / macOS)](#running-locally)
9. [Running with Docker Compose](#running-with-docker-compose)
10. [Administrator Login & Provisioning](#administrator-login--provisioning)
11. [File Upload & Parsing Guide](#file-upload--parsing-guide)
12. [API Documentation](#api-documentation)
13. [Security Measures](#security-measures)
14. [Testing Instructions](#testing-instructions)
15. [PDF & OCR Limitations](#pdf--ocr-limitations)
16. [Troubleshooting](#troubleshooting)

---

## Problem Statement & Objectives
During college examinations, students frequently struggle to locate their assigned examination venues, hall numbers, blocks, floors, rows, seats, dates, and timings.

**Objectives:**
- Provide an instant, zero-clutter **Student Seat Finder Portal** keyed strictly on registration number.
- Provide a secure **Administrator Management Portal** for uploading, validating, editing, and managing real examination seating files.
- Support multi-format document extraction (Excel, CSV, text-based PDF, and scanned images/PDFs via OCR).
- Ensure full auditability with upload history, duplicate detection, and server-side validation.
- Persist all seating arrangements in MongoDB with no dummy or simulated records.

---

## Key Features
- **Student Seat Finder Portal (`/`):**
  - Clean, mobile-responsive landing page with college logo placeholder, welcome message, and registration number search.
  - Automatic whitespace trimming and case normalization.
  - Displays all matching examinations when a student has multiple exams.
  - Auto-derives weekday (`Monday`, `Tuesday`, etc.) from valid exam dates if not supplied.
  - Print-ready seat slip support.
  - Clear, exact feedback for empty input, not found, empty database, and server errors.
  - Encouraging motivational section at the bottom.
- **Secure Administrator Portal (`/admin-login.html`):**
  - Environment-provisioned admin account (`admin@college.in`) with **BCrypt (cost 12)** hashing.
  - Show/hide password toggle, session rotation on login, CSRF protection, and role-based authorization.
  - Zero public admin registration endpoints.
- **Admin Dashboard (`/admin-dashboard.html`):**
  - Live MongoDB statistics: Total Exam Records, Unique Students, Total Examinations, Successful Uploads, Active Exam Halls.
  - Recent uploads log (displays zeros cleanly when database is empty).
- **Document Upload & Preview Pipeline (`/upload-exam.html`):**
  - Drag-and-drop or browse for `.xlsx`, `.xls`, `.csv`, `.pdf`, `.jpg`, `.jpeg`, `.png`.
  - Magic-byte, extension, MIME type, and file size validation.
  - Automatic column alias recognition **plus** manual column remapping UI.
  - Excel multi-sheet selector, merged-cell resolution, and Excel date/time cell parsing.
  - OpenCSV delimiter auto-detection (`,`, `;`, `\t`, `|`) and quoted-field handling.
  - Apache PDFBox multi-page text extraction + contextual header metadata detection.
  - Tess4J / Tesseract OCR for images and scanned PDFs with confidence metrics.
  - Inline editable preview table, invalid-row removal, duplicate detection (`SKIP` or `UPDATE`), raw extracted text viewer, cancel option, and partial-failure reporting.
- **Record Management & Upload History (`/view-records.html`):**
  - Paginated records table with search by registration number and filters by exam name, date, and hall.
  - Edit modal and delete confirmation modal with immediate reflection on the Student Portal.
  - Complete upload history audit trail with per-batch error/summary details.

---

## Technology Stack
- **Frontend:** HTML5, CSS3, Vanilla JavaScript (ES6+), Fetch API, inline SVG icons, responsive CSS Grid/Flexbox (no React/Angular/Vue, zero external CDN dependencies).
- **Backend:** Java 21 LTS, Spring Boot 3.4.3, Spring Web, Spring Data MongoDB, Spring Security 6, Spring Validation, Spring Boot DevTools, Maven.
- **Database:** MongoDB (local or MongoDB Atlas).
- **Document Processing:** Apache POI 5.3.0 (`.xlsx`/`.xls`), OpenCSV 5.9 (`.csv`), Apache PDFBox 2.0.32 (`.pdf`), Tess4J 5.7.0 / Tesseract OCR (images & scanned PDFs).
- **Testing:** JUnit 5, Mockito, Spring Boot Test, Spring Security Test, MockMvc.

---

## System & Database Architecture
```
[ Student Browser ]   [ Admin Browser ]
         \                 /
     (Same-Origin HTTPS/HTTP + CSRF Cookie + Session)
                  |
       [ Spring Boot 3.4.3 ]
         ├── SecurityFilterChain (BCrypt, RBAC, CSRF, Rate Limit, CSP)
         ├── Static Frontend Serving (../frontend or classpath:/static)
         ├── REST Controllers (/api/student/**, /api/admin/**, /api/auth/csrf)
         ├── Services (Search, Auth, Dashboard, CRUD, Upload Orchestration)
         └── Document Parsers (POI, OpenCSV, PDFBox, Tess4J OCR)
                  |
             [ MongoDB ]
               ├── admins          (unique index: email)
               ├── exam_records    (unique compound: registerNoNormalized + examNameNormalized + examDate)
               └── upload_history  (indexed: uploadTimestamp)
```

### MongoDB Collections
- **`admins`:** `id`, `email`, `passwordHash` (BCrypt), `role` (`ADMIN`), `active`, `createdAt`, `updatedAt`.
- **`exam_records`:** `id`, `registerNo`, `registerNoNormalized`, `examName`, `examNameNormalized`, `examDate`, `examDay`, `startTime`, `endTime`, `hallNumber`, `block`, `floor`, `seatNumber`, `rowNumber`, `uploadBatchId`, `createdAt`, `updatedAt`.
- **`upload_history`:** `id`, `originalFileName`, `fileType`, `fileSizeBytes`, `uploadedBy`, `uploadTimestamp`, `totalExtractedRecords`, `successfulRecords`, `updatedRecords`, `skippedRecords`, `failedRecords`, `duplicateRecords`, `status`, `notes`, `errors`.

---

## Folder Structure
```
examhallseater/
├── frontend/
│   ├── index.html
│   ├── admin-login.html
│   ├── admin-dashboard.html
│   ├── upload-exam.html
│   ├── view-records.html
│   ├── css/
│   │   ├── common.css
│   │   ├── student.css
│   │   ├── login.css
│   │   └── dashboard.css
│   ├── js/
│   │   ├── api.js
│   │   ├── student.js
│   │   ├── auth.js
│   │   ├── dashboard.js
│   │   ├── upload.js
│   │   └── records.js
│   └── assets/
│       └── images/
│           └── college-logo.svg
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/
│       │   ├── java/com/college/exam/
│       │   │   ├── ExamSeatFinderApplication.java
│       │   │   ├── config/
│       │   │   ├── controller/
│       │   │   ├── dto/
│       │   │   ├── exception/
│       │   │   ├── model/
│       │   │   ├── repository/
│       │   │   ├── security/
│       │   │   ├── service/
│       │   │   │   └── parser/
│       │   │   └── util/
│       │   └── resources/
│       │       └── application.properties
│       └── test/java/com/college/exam/
├── Dockerfile
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

---

## Prerequisites
- **Java JDK 21** (or 17+)
- **Apache Maven 3.9+**
- **MongoDB 6.0 / 7.0** (local service or MongoDB Atlas cluster)
- *(Optional, for image & scanned PDF OCR)* **Tesseract OCR** with `eng.traineddata`

---

## Environment Configuration
Copy `.env.example` to `.env` (or export the variables in your shell). Never commit `.env`.

| Variable | Description | Default |
|---|---|---|
| `SERVER_PORT` | HTTP server port | `8080` |
| `MONGODB_URI` | MongoDB connection string (local or Atlas SRV) | `mongodb://localhost:27017/smart_exam_seat_finder` |
| `MONGODB_DATABASE` | MongoDB database name | `smart_exam_seat_finder` |
| `ADMIN_EMAIL` | Initial administrator email | `admin@college.in` |
| `ADMIN_INITIAL_PASSWORD` | Initial administrator password (min 8 chars, required to auto-create admin) | *(empty — must be set)* |
| `COOKIE_SECURE` | Set `true` behind HTTPS | `false` |
| `SESSION_TIMEOUT` | Admin session timeout | `30m` |
| `MAX_UPLOAD_SIZE` | Max multipart upload size | `15MB` |
| `TESSDATA_PREFIX` | Path to Tesseract `tessdata` folder | *(optional)* |
| `OCR_LANGUAGE` | Tesseract language code | `eng` |
| `OCR_MIN_CONFIDENCE` | Minimum OCR confidence threshold (%) | `60` |
| `RATE_LIMIT_STUDENT_PER_MINUTE` | Public student search requests per minute per IP | `60` |
| `RATE_LIMIT_LOGIN_PER_MINUTE` | Login attempts per minute per IP | `10` |

---

## Running Locally

### Windows (PowerShell)
```powershell
$env:MONGODB_URI = "mongodb://localhost:27017/smart_exam_seat_finder"
$env:MONGODB_DATABASE = "smart_exam_seat_finder"
$env:ADMIN_EMAIL = "admin@college.in"
$env:ADMIN_INITIAL_PASSWORD = "YourStrongAdminPassword123!"
# Optional OCR path:
# $env:TESSDATA_PREFIX = "C:\Program Files\Tesseract-OCR\tessdata"

cd backend
mvn clean package
java -jar target/smart-exam-seat-finder-1.0.0.jar
```

### Linux / macOS (Bash)
```bash
export MONGODB_URI="mongodb://localhost:27017/smart_exam_seat_finder"
export MONGODB_DATABASE="smart_exam_seat_finder"
export ADMIN_EMAIL="admin@college.in"
export ADMIN_INITIAL_PASSWORD="YourStrongAdminPassword123!"
# Optional OCR path:
# export TESSDATA_PREFIX="/usr/share/tesseract-ocr/5/tessdata"

cd backend
mvn clean package
java -jar target/smart-exam-seat-finder-1.0.0.jar
```

### Access the Application
- **Student Seat Finder Portal:** `http://localhost:8080/`
- **Admin Login Portal:** `http://localhost:8080/admin-login.html`

---

## Running with Docker Compose
Docker Compose starts both **MongoDB 7.0** and the **Spring Boot app with Tesseract OCR pre-installed**:
```bash
cp .env.example .env
# Edit .env and set a strong ADMIN_INITIAL_PASSWORD
docker compose up --build -d
```

---

## Administrator Login & Provisioning
1. On startup, `AdminInitializer` checks whether an account exists for `ADMIN_EMAIL`.
2. If it does **not** exist and `ADMIN_INITIAL_PASSWORD` is provided (at least 8 characters), it hashes the password with **BCrypt (cost 12)** and inserts the admin into the `admins` collection.
3. If the account already exists, it is **never** overwritten on restart.
4. No passwords appear in frontend HTML/JS or source control.

---

## File Upload & Parsing Guide
Supported columns (flexible header aliases are recognized automatically, and manual remapping is available in the UI):

| Field | Accepted Header Examples | Required |
|---|---|---|
| Register Number | `Register Number`, `Reg No`, `Registration No`, `Roll No`, `USN` | Yes |
| Exam Name | `Exam Name`, `Examination`, `Subject`, `Course Name`, `Paper` | Yes |
| Exam Date | `Exam Date`, `Date of Exam`, `Date` (`YYYY-MM-DD`, `DD/MM/YYYY`, `DD-MMM-YYYY`, Excel dates) | Yes |
| Exam Day | `Exam Day`, `Day` (auto-derived from date if omitted) | No |
| Start Time / End Time | `Start Time`, `From`, `End Time`, `To`, or combined `Timing` (`09:30 AM - 12:30 PM`) | Recommended |
| Hall Number | `Hall Number`, `Hall No`, `Exam Hall`, `Room No`, `Venue` | Yes |
| Block | `Block`, `Building`, `Building Block`, `Wing` | Recommended |
| Floor | `Floor`, `Floor Number`, `Level` | Recommended |
| Seat Number | `Seat Number`, `Seat No`, `Bench No`, `Desk No` | Yes |
| Row Number | `Row Number`, `Row No`, `Row` | Recommended |

**Duplicate Strategy:** Uniqueness is enforced using the composite key `(registerNo, examName, examDate)` so one student can have multiple examinations on different dates/subjects without collision. Duplicates are flagged in the preview for explicit `Skip` or `Update` action.

---

## API Documentation

### Public Endpoints
| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/auth/csrf` | Issues CSRF token cookie (`XSRF-TOKEN`) |
| `GET` | `/api/public/config` | Returns non-sensitive UI config & OCR availability |
| `GET` | `/api/student/seat/{registerNo}` | Retrieves all seating records for a registration number |
| `GET` | `/api/student/exams/{registerNo}` | Alias returning all exams for a registration number |

### Administrator Endpoints (requires `ROLE_ADMIN` session + CSRF header on mutating calls)
| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/admin/login` | Authenticates admin & creates secure session |
| `POST` | `/api/admin/logout` | Invalidates session & clears auth context |
| `GET` | `/api/admin/me` | Returns authenticated admin profile |
| `GET` | `/api/admin/dashboard/statistics` | Returns live MongoDB statistics & recent uploads |
| `GET` | `/api/admin/upload/capabilities` | Returns supported extensions & OCR availability |
| `POST` | `/api/admin/upload/preview` | Multipart upload; parses & validates preview rows |
| `POST` | `/api/admin/upload/remap` | Re-maps columns or switches Excel sheet |
| `POST` | `/api/admin/upload/revalidate` | Re-validates edited preview rows against backend & MongoDB |
| `POST` | `/api/admin/upload/confirm` | Validates & imports approved rows to MongoDB |
| `POST` | `/api/admin/upload/cancel` | Cancels active preview & optionally logs cancellation |
| `GET` | `/api/admin/upload/history` | Paginated upload history |
| `GET` | `/api/admin/upload/{uploadId}` | Detailed summary for one upload batch |
| `GET` | `/api/admin/exams` | Paginated search/filter (`registerNo`, `examName`, `examDate`, `hallNumber`) |
| `GET` | `/api/admin/exams/filters` | Distinct exam names, dates, and halls for filter dropdowns |
| `GET` | `/api/admin/exams/{id}` | Single examination record |
| `PUT` | `/api/admin/exams/{id}` | Update examination seating record |
| `DELETE` | `/api/admin/exams/{id}` | Delete examination seating record |

---

## Security Measures
- **BCrypt password hashing** (strength 12).
- **Session fixation protection** (rotates HTTP session on login).
- **CSRF protection** via `CookieCsrfTokenRepository` (`XSRF-TOKEN` / `X-XSRF-TOKEN`).
- **Role-based access control** on both `/api/admin/**` APIs and admin HTML pages.
- **Per-IP rate limiting** on public student searches and admin login attempts.
- **Strict file validation:** extension allowlist, MIME check, magic-byte verification, max size limit, filename sanitization.
- **NoSQL injection prevention:** typed Spring Data queries and `Pattern.quote(...)` escaping on regex filters.
- **XSS prevention:** output HTML escaping across all JS DOM rendering + strict `Content-Security-Policy` (`script-src 'self'`).
- **Safe error handling:** stack traces and internal exception details are never leaked to clients.

---

## Testing Instructions
Run the full automated unit and MockMvc test suite:
```bash
cd backend
mvn test
```

End-to-end manual verification flow:
1. Start MongoDB and the Spring Boot application with `ADMIN_INITIAL_PASSWORD` set.
2. Open `/` — search any registration number and confirm the empty-database message appears.
3. Open `/admin-login.html`, verify invalid credentials show `"Invalid email or password."`, then sign in with your configured admin account.
4. On `/admin-dashboard.html`, confirm all statistics start at `0`.
5. On `/upload-exam.html`, upload a real `.xlsx`, `.csv`, `.pdf`, or image file, verify preview, edit any row if needed, and click **Confirm Import to MongoDB**.
6. Return to `/` (or log out first) and search a registration number from your uploaded file. Confirm hall, block, floor, seat, row, date, day, and timing match accurately.
7. Search a non-existent registration number and confirm `"No examination seating details found for this registration number."` appears.
8. Verify unauthenticated calls to `/api/admin/exams` return HTTP `401`.

---

## PDF & OCR Limitations
- **Text-based PDFs** work best when structured with clear column headers and consistent spacing, tabs, or `|` delimiters. Complex multi-column or heavily styled PDF layouts may fall back to heuristic extraction; always inspect the **Raw Extracted Text** panel and edit rows before confirming import.
- **Scanned PDFs & images** require Tesseract OCR native binaries and traineddata (`eng.traineddata`) installed on the host machine (included automatically in the Docker image). Because OCR can misread characters (e.g., `0` vs `O`, `1` vs `I`), **low-confidence rows are unchecked by default** and must be manually reviewed and corrected before importing.
- For the highest accuracy and speed with large seating sheets, prefer **Excel (`.xlsx`/`.xls`)** or **CSV (`.csv`)**.

---

## Troubleshooting
- **MongoDB connection refused:** Confirm `mongod` is running on port `27017` or check your `MONGODB_URI` (for MongoDB Atlas, ensure your IP is allowlisted).
- **Admin login says invalid credentials:** Confirm `ADMIN_INITIAL_PASSWORD` was set *before* the first startup. Check application startup logs to verify `Initial administrator account '...' provisioned securely.`
- **OCR error on image upload:** Install Tesseract OCR (`winget install UB-Mannheim.TesseractOCR` on Windows or `apt install tesseract-ocr tesseract-ocr-eng` on Ubuntu/Debian) and set `TESSDATA_PREFIX` to the `tessdata` directory.
- **403 Forbidden on POST/PUT/DELETE:** Ensure cookies are enabled and the `X-XSRF-TOKEN` header matches the `XSRF-TOKEN` cookie (handled automatically by the frontend `api.js`).
