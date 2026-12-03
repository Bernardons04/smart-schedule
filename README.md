# SmartSchedule — Smart Appointment Scheduling Platform

SmartSchedule is an appointment scheduling platform designed for service-based businesses such as barbershops, salons, clinics, and independent professionals. It simplifies day-to-day operations by enabling business owners and staff to manage service catalogs, team members, working hours, and appointment schedules through an intuitive dashboard. At the same time, it provides clients with dedicated public booking pages where they can explore services, select preferred professionals, check available time slots, and confirm appointments without back-and-forth communication.

<p align="center">
  <a href="https://smartschedule-app.vercel.app">
    <strong>🚀 Live Demo — Try SmartSchedule</strong>
  </a>
</p>

![SmartSchedule Landing Page](frontend/public/images/landing/hero-section.png)

---

## Features

- **Public Booking Pages**: Responsive, branded scheduling pages for each registered organization (`/schedule/[slug]`).
- **Appointment Availability**: Dynamic calculation of open booking slots based on active working hours, service durations, and booked intervals.
- **Appointment Management**: Visual scheduling hub with interactive calendar and filterable tabular views.
- **Service and Catalog Control**: Organization catalog configuration with custom durations, pricing snapshots, and image uploads.
- **Team & Schedule Administration**: Professional profiles linked to specific services, custom shift schedules, and planned time-off blocks.
- **Appointment Status Management**: Manage appointments with statuses such as `CONFIRMED`, `COMPLETED`, `NO_SHOW`, and `CANCELED`.
- **Authentication**: User authentication and session management powered by Supabase Auth with Google OAuth.

---

## Application Preview

| Dashboard & Metrics | Public Customer Booking |
| :---: | :---: |
| ![Dashboard Overview](frontend/public/images/landing/dashboard-overview.png) <br> *Operational dashboard with scheduling metrics and quick access* | ![Public Booking Page](frontend/public/images/landing/public-booking-page.png) <br> *Public booking flow with date, time, and professional selection* |

| Calendar & Table Appointments | Team & Member Management |
| :---: | :---: |
| ![Appointments Management](frontend/public/images/landing/appointments-management.png) <br> *Interactive appointment management with calendar and list views* | ![Team Management](frontend/public/images/landing/team-management.png) <br> *Professional roster, roles, and shift configurations* |

<p align="center">
  <img src="frontend/public/images/landing/services-management.png" alt="Services Management" width="85%" />
  <br>
  <em>Service catalog configuration with pricing and durations</em>
</p>

---

## Tech Stack

- **Backend:** Java 21, Spring Boot, Spring Security, Spring Data JPA, Hibernate
- **Frontend:** TypeScript, React, Next.js, Tailwind CSS
- **Database:** PostgreSQL, Supabase, Flyway
- **Authentication:** Supabase Auth, Google OAuth
- **Infrastructure:** Docker, Render, Vercel

---

## Deployment

- **Frontend:** Hosted on [Vercel](https://smartschedule-app.vercel.app).
- **Backend:** Containerized with Docker and deployed as a web service on Render.
- **Database, Auth & Storage:** Managed on Supabase (PostgreSQL database, authentication service, and object storage).

---

## Technical Overview

### Modular Architecture
The backend is structured into domain modules to keep business rules separated:
- `identity`: User profile synchronization, identity mapping, and JWT validation.
- `organization`: Organization boundaries, memberships, roles (`OWNER` and `COLLABORATOR`), and professional profiles.
- `catalog`: Service definitions, pricing snapshots, working hours, and professional-service associations.
- `booking`: Core appointment scheduling, time-off periods, status management, and slot availability calculations.
- `common`: Cross-cutting technical concerns, including security filter chains, global exception handlers, and shared configurations.

### Appointment Availability
Booking availability is calculated entirely by the backend when requested by the public page:
- The backend evaluates the professional's configured working hours for the selected day of the week.
- Candidate appointment slots are generated in 30-minute intervals according to the duration of the chosen service.
- Slots falling in the past, outside active working shifts, during existing active bookings (`CONFIRMED`, `COMPLETED`, `NO_SHOW`), or overlapping with scheduled time-off periods are excluded.
- The frontend receives only valid, bookable slots and renders them directly for selection.

### Appointment Conflict Prevention
Double bookings are prevented through a combination of application-level checks and database constraints:
- During booking creation, the backend validates slot availability before persisting the record.
- As a definitive guard against concurrent requests, PostgreSQL enforces a GiST exclusion constraint on active bookings for the same professional. If simultaneous requests target overlapping intervals, the database rejects the conflicting insert, and the backend returns a clear conflict response to the client.

---

## Running Locally

### Prerequisites
- **Java 21 JDK**
- **Node.js 20+** and **npm**
- **PostgreSQL 15+** (or a Supabase project) with the `btree_gist` extension enabled

### 1. Database Setup
The application uses two database roles:
- An administrative user (`postgres`) with DDL privileges to execute Flyway migrations.
- An application runtime user (`smartschedule_app`) with DML privileges (`SELECT`, `INSERT`, `UPDATE`, `DELETE`) used by Spring Boot during normal execution.

### 2. Backend Setup
1. Navigate to the `backend/` directory:
   ```bash
   cd backend
   ```
2. Create `.env` based on `.env.example`:
   ```bash
   cp .env.example .env
   ```
   Configure the database connection (`DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`), Flyway credentials (`FLYWAY_USER`, `FLYWAY_PASSWORD`), and your Supabase keys (`SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `SUPABASE_JWT_ISSUER`, `SUPABASE_JWT_JWK_SET_URI`).
3. Run the backend:
   ```bash
   ./mvnw spring-boot:run
   ```
   The API will start on `http://localhost:8080`.

### 3. Frontend Setup
1. Navigate to the `frontend/` directory:
   ```bash
   cd frontend
   ```
2. Create `.env.local` based on `.env.example`:
   ```bash
   cp .env.example .env.local
   ```
   Configure `NEXT_PUBLIC_API_URL=http://localhost:8080` and your Supabase credentials (`NEXT_PUBLIC_SUPABASE_URL` and `NEXT_PUBLIC_SUPABASE_ANON_KEY`).
3. Install dependencies and start the development server:
   ```bash
   npm install
   npm run dev
   ```
   Open `http://localhost:3000` in your browser.

---

## Project Scope

SmartSchedule was developed as a personal portfolio project to practice and deepen skills in Java and Spring Boot by building a realistic, fullstack appointment scheduling system. In addition to backend service design, the project involves real-world business rules, relational data modeling with PostgreSQL, and integration with a modern frontend.

The scope was intentionally focused on the core scheduling workflow. As part of this MVP scope:
- **Single Service per Booking**: Appointments are booked for one service at a time.
- **No Integrated Online Payment**: Payment processing is not integrated into the application.
- **No Automated Rescheduling**: The application does not provide a dedicated rescheduling flow; customers can cancel an appointment and create a new booking.
- **No Multi-Business Marketplace**: The system focuses on individual business management and dedicated organization booking links rather than a centralized consumer discovery marketplace.
