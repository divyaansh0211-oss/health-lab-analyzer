# 🩺 Smart Health Lab Analyzer & Auto Health Score Portal

> **Turn confusing multi-page blood test PDFs into a clear, color-coded Health Score (0–100) with private multi-user cloud storage.**

### 🔗 Live Project Links
* **🌐 Live Web & Mobile App:** https://onrender.com
* **💻 GitHub Repository:** https://github.com
* **🎬 Demo Video:** *(Paste your Unlisted YouTube video link here)*

---

## 💡 Inspiration
Diagnostic lab reports are often 5 to 15 pages long, packed with dense medical abbreviations and reference ranges that everyday patients and families struggle to understand. Many families also lose track of past reports, doctor contact numbers, and follow-up dates across scattered WhatsApp PDFs and paper files. 

I built **Smart Health Lab Analyzer** to automatically extract lab parameters from medical PDFs and images, evaluate each result against biological reference ranges, and organize family health records in one private, accessible web and mobile portal.

---

## ✨ What It Does
* **📄 Multi-Page PDF & Image Auto-Extraction:** Upload any digital lab report PDF or scanned prescription photo (`.pdf`, `.jpg`, `.png`). The app scans every page, extracts patient details, lab/doctor names, phone numbers, test packages, and individual test parameters automatically.
* **📊 Row-by-Row Reference Range Evaluation:** Compares each observed lab value against its biological reference interval (supporting `min - max`, `<`, `>`, and `up to` formats) and classifies every parameter as **Perfect**, **Good**, **Need Improvement**, or **Bad**.
* **💯 Auto Health Score (0–100):** Calculates an overall Health Score out of 100 based on all detected parameters so users can grasp their report at a glance.
* **🔒 Private Multi-User Accounts & Data Isolation:** Users can sign up with their own User ID and password (secured with SHA-256 hashing). Every user's patients, reports, and uploaded files are isolated in their own private workspace.
* **📅 Appointment Tracker & Printable Clinical Summary:** Tracks upcoming doctor visits with a dashboard alert banner and generates clean, hospital-style printable PDF summaries.

---

## 🛠️ How I Built It
* **Backend & Server:** Built in pure Java using `com.sun.net.httpserver.HttpServer` (developed initially in BlueJ and containerized with **Docker**).
* **Document & OCR Pipeline:** Integrated **PDF.js** for spatial `X/Y` coordinate row reconstruction across multi-page lab PDFs, paired with **Tesseract.js v5** for client-side Optical Character Recognition (OCR) on scanned images.
* **Database & Security:** Connected to **Neon Serverless PostgreSQL** via JDBC (`java.sql.*`) with SHA-256 password hashing, `HttpOnly` session cookies, and user-level (`owner_id`) database isolation, with automatic local file fallback for offline desktop use.
* **Cloud Deployment:** Deployed live on **Render** via GitHub CI/CD as a responsive web app installable on mobile home screens.

---

## 🧩 Challenges I Ran Into
* **Multi-Line PDF Layouts:** Different pathology labs print test names, values, units, and reference ranges across slightly offset vertical coordinates or wrapped lines. I solved this by grouping PDF text items by `Y`-coordinate tolerance and merging adjacent lines before pattern matching.
* **Zero-Framework Cloud Deployment:** Deploying a pure Java application without Maven or Spring Boot required writing a custom `Dockerfile` to fetch the PostgreSQL JDBC driver, compile the source code, and bind dynamically to cloud environment ports (`PORT` and `DATABASE_URL`).

---

## 🚀 What's Next
* Adding longitudinal health trend charts to track markers like HbA1c, Hemoglobin, and Vitamin D across multiple months.
* Supporting multi-language report summaries so elderly family members can read insights in regional Indian languages.
* https://youtu.be/avjpU3Ovi6c

---

> *⚠️ **Disclaimer:** This tool is built for educational and personal health-record organization purposes only and does not provide medical diagnosis or professional healthcare advice.*
