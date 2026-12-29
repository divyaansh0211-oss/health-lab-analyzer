import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class HealthWebServer {

    static class HealthReport {
        String date, testName, result, doctor, doctorPhone, nextAppointment, fileName;
        int healthScore;
        HealthReport(String testName, String result, String doctor, String doctorPhone, String nextAppointment, String fileName, int healthScore) {
            this.date = LocalDate.now().toString();
            this.testName = testName;
            this.result = result;
            this.doctor = doctor;
            this.doctorPhone = doctorPhone;
            this.nextAppointment = nextAppointment;
            this.fileName = fileName;
            this.healthScore = healthScore;
        }
    }

    static class Person {
        String id, name, bloodGroup;
        int age;
        List<HealthReport> reports = new ArrayList<>();
        Person(String id, String name, int age, String bloodGroup) {
            this.id = id;
            this.name = name;
            this.age = age;
            this.bloodGroup = bloodGroup;
        }
    }

    private static Map<String, Person> database = new LinkedHashMap<>();
    private static final String DATA_FILE = "health_records.txt";
    private static final String UPLOAD_DIR = "uploads";
    private static Connection dbConn = null;

    public static void main(String[] args) throws Exception {
        new File(UPLOAD_DIR).mkdirs();
        initStorage();

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", HealthWebServer::handleHome);
        server.createContext("/addPerson", HealthWebServer::handleAddPerson);
        server.createContext("/addReport", HealthWebServer::handleAddReport);
        server.createContext("/deletePerson", HealthWebServer::handleDeletePerson);
        server.createContext("/deleteReport", HealthWebServer::handleDeleteReport);
        server.createContext("/print", HealthWebServer::handlePrintReport);
        server.createContext("/uploads", HealthWebServer::handleServeFile);
        server.setExecutor(null);
        server.start();

        System.out.println("====================================================");
        System.out.println("SMART HEALTH LAB ANALYZER RUNNING ON PORT: " + port);
        System.out.println("====================================================");
    }

    private static void initStorage() {
        String rawDbUrl = System.getenv("DATABASE_URL");
        if (rawDbUrl != null && !rawDbUrl.trim().isEmpty()) {
            try {
                URI uri = new URI(rawDbUrl.replaceFirst("^postgres://", "postgresql://"));
                String userInfo = uri.getUserInfo();
                String user = userInfo.split(":")[0];
                String pass = userInfo.split(":")[1];
                String jdbcUrl = "jdbc:postgresql://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "") + uri.getPath() + "?sslmode=require";
                dbConn = DriverManager.getConnection(jdbcUrl, user, pass);
                try (Statement st = dbConn.createStatement()) {
                    st.execute("CREATE TABLE IF NOT EXISTS persons (id VARCHAR(64) PRIMARY KEY, name VARCHAR(255), age INT, blood_group VARCHAR(32))");
                    st.execute("CREATE TABLE IF NOT EXISTS reports (id SERIAL PRIMARY KEY, person_id VARCHAR(64) REFERENCES persons(id) ON DELETE CASCADE, r_date VARCHAR(32), test_name TEXT, result TEXT, doctor VARCHAR(255), doctor_phone VARCHAR(64), next_appt VARCHAR(32), file_name VARCHAR(255), file_data TEXT, health_score INT)");
                }
                loadFromPostgres();
                System.out.println("Connected to Neon PostgreSQL Cloud Storage!");
                return;
            } catch (Exception e) {
                System.out.println("Postgres fallback to local file: " + e.getMessage());
                dbConn = null;
            }
        }
        loadFromFile();
    }

    private static void loadFromPostgres() throws SQLException {
        database.clear();
        try (Statement st = dbConn.createStatement(); ResultSet rs = st.executeQuery("SELECT id, name, age, blood_group FROM persons")) {
            while (rs.next()) {
                String id = rs.getString("id");
                database.put(id, new Person(id, rs.getString("name"), rs.getInt("age"), rs.getString("blood_group")));
            }
        }
        try (Statement st = dbConn.createStatement(); ResultSet rs = st.executeQuery("SELECT * FROM reports ORDER BY id ASC")) {
            while (rs.next()) {
                Person p = database.get(rs.getString("person_id"));
                if (p != null) {
                    String fName = rs.getString("file_name");
                    String fData = rs.getString("file_data");
                    if (fName != null && !fName.isEmpty() && fData != null && !fData.isEmpty()) {
                        try { Files.write(Paths.get(UPLOAD_DIR, fName), Base64.getDecoder().decode(fData)); } catch (Exception ignored) {}
                    }
                    HealthReport r = new HealthReport(rs.getString("test_name"), rs.getString("result"), rs.getString("doctor"), rs.getString("doctor_phone"), rs.getString("next_appt"), fName == null ? "" : fName, rs.getInt("health_score"));
                    r.date = rs.getString("r_date");
                    p.reports.add(r);
                }
            }
        }
    }

    private static String renderLabTable(String rawResult, int score) {
        if (rawResult == null || rawResult.trim().isEmpty()) return "";
        String[] rows = rawResult.split("\\r?\\n");
        boolean hasStructuredRows = false;
        for (String r : rows) {
            if (r.contains("::")) { hasStructuredRows = true; break; }
        }
        if (!hasStructuredRows) {
            return "<div style='margin-top:4px;'>" + escapeHtml(rawResult) + "</div>";
        }

        String scoreColor = score >= 85 ? "#198754" : score >= 65 ? "#0d6efd" : score >= 45 ? "#fd7e14" : "#dc3545";
        String scoreLabel = score >= 85 ? "Perfect" : score >= 65 ? "Good" : score >= 45 ? "Need Improvement" : "Bad / Attention";

        StringBuilder sb = new StringBuilder();
        if (score > 0) {
            sb.append("<div style='margin-bottom:8px; display:inline-block; background:").append(scoreColor)
              .append("; color:white; padding:4px 12px; border-radius:20px; font-weight:bold; font-size:12.5px;'>")
              .append("Auto Health Score: ").append(score).append("/100 (").append(scoreLabel).append(")</div>");
        }
        sb.append("<table class='lab-subtable'><tr><th>Lab Test Parameter</th><th>Test Value</th><th>Reference Range</th><th>Status</th></tr>");
        for (String r : rows) {
            if (r.trim().isEmpty()) continue;
            String[] cols = r.split("::", -1);
            if (cols.length >= 4) {
                String status = cols[3].trim();
                String badgeStyle = status.equalsIgnoreCase("Perfect") ? "background:#d1e7dd; color:#0f5132;"
                        : status.equalsIgnoreCase("Good") ? "background:#cfe2ff; color:#084298;"
                        : status.equalsIgnoreCase("Need Improvement") ? "background:#fff3cd; color:#664d03;"
                        : "background:#f8d7da; color:#842029;";
                sb.append("<tr><td><b>").append(escapeHtml(cols[0].trim())).append("</b></td>")
                  .append("<td>").append(escapeHtml(cols[1].trim())).append("</td>")
                  .append("<td>").append(escapeHtml(cols[2].trim())).append("</td>")
                  .append("<td><span style='padding:2px 8px; border-radius:12px; font-weight:bold; font-size:11.5px; ").append(badgeStyle).append("'>")
                  .append(escapeHtml(status)).append("</span></td></tr>");
            } else {
                sb.append("<tr><td colspan='4'>").append(escapeHtml(r)).append("</td></tr>");
            }
        }
        sb.append("</table>");
        return sb.toString();
    }
 private static void handleHome(HttpExchange exchange) throws IOException {
        Map<String, String> queryParams = parseQuery(exchange.getRequestURI().getRawQuery());
        String search = queryParams.getOrDefault("q", "").trim().toLowerCase();

        StringBuilder personOptions = new StringBuilder();
        StringBuilder recordsHtml = new StringBuilder();
        StringBuilder appointmentsHtml = new StringBuilder();
        int matchCount = 0;
        String todayStr = LocalDate.now().toString();

        for (Person p : database.values()) {
            personOptions.append("<option value='").append(escapeHtml(p.id)).append("'>")
                         .append(escapeHtml(p.id)).append(" - ").append(escapeHtml(p.name)).append("</option>");

            int latestScore = 0;
            for (HealthReport r : p.reports) {
                if (r.healthScore > 0) latestScore = r.healthScore;
                if (r.nextAppointment != null && !r.nextAppointment.isEmpty() && r.nextAppointment.compareTo(todayStr) >= 0) {
                    appointmentsHtml.append("<div class='appt-item'>")
                        .append("<b>").append(escapeHtml(r.nextAppointment)).append("</b> &mdash; ")
                        .append(escapeHtml(p.name)).append(" (").append(escapeHtml(p.id)).append(") with <b>")
                        .append(escapeHtml(r.doctor)).append("</b>")
                        .append(r.doctorPhone.isEmpty() ? "" : " (Ph: " + escapeHtml(r.doctorPhone) + ")")
                        .append("</div>");
                }
            }

            if (!search.isEmpty() &&
                !p.id.toLowerCase().contains(search) &&
                !p.name.toLowerCase().contains(search)) {
                continue;
            }
            matchCount++;

            String headerScoreBadge = latestScore > 0
                ? " &nbsp;|&nbsp; <span style='background:#198754; padding:2px 9px; border-radius:12px; font-size:12px;'>Health Score: " + latestScore + "/100</span>"
                : "";

            recordsHtml.append("<div class='card'>")
                       .append("<div class='card-header'>")
                       .append("<div><b>").append(escapeHtml(p.name)).append("</b> (ID: ").append(escapeHtml(p.id))
                       .append(") &nbsp;|&nbsp; Age: ").append(p.age)
                       .append(" &nbsp;|&nbsp; Blood: <span class='badge'>").append(escapeHtml(p.bloodGroup)).append("</span>")
                       .append(headerScoreBadge).append("</div>")
                       .append("<div class='actions'>")
                       .append("<a class='btn-sm btn-print' href='/print?id=").append(escapeHtml(p.id)).append("' target='_blank'>Print / PDF</a>")
                       .append("<form action='/deletePerson' method='post' style='display:inline;' onsubmit=\"return confirm('Delete this person and all their reports?');\">")
                       .append("<input type='hidden' name='id' value='").append(escapeHtml(p.id)).append("'>")
                       .append("<button type='submit' class='btn-sm btn-del'>Delete Person</button>")
                       .append("</form></div></div><div class='card-body'>");

            if (p.reports.isEmpty()) {
                recordsHtml.append("<p style='color:gray; margin:0;'>No health reports or prescriptions added yet.</p>");
            } else {
                for (int i = 0; i < p.reports.size(); i++) {
                    HealthReport r = p.reports.get(i);
                    String docDisplay = escapeHtml(r.doctor) + (r.doctorPhone.isEmpty() ? "" : " (Ph: " + escapeHtml(r.doctorPhone) + ")");
                    String apptDisplay = r.nextAppointment.isEmpty() ? "" : " &nbsp;|&nbsp; <b>Next Appt:</b> <span class='appt-badge'>" + escapeHtml(r.nextAppointment) + "</span>";
                    String fileDisplay = r.fileName.isEmpty() ? ""
                        : "<a class='btn-sm btn-file' href='/uploads/" + escapeHtml(r.fileName) + "' target='_blank'>View Original PDF/Img</a>";

                    recordsHtml.append("<div style='border:1px solid #dee2e6; border-radius:8px; padding:12px; margin-bottom:12px; background:#fcfcfd;'>")
                               .append("<div style='display:flex; justify-content:space-between; align-items:center; flex-wrap:wrap; gap:8px; margin-bottom:8px;'>")
                               .append("<div><b>").append(escapeHtml(r.testName)).append("</b> &mdash; <small>Date: ").append(escapeHtml(r.date))
                               .append(" | Dr/Lab: ").append(docDisplay).append("</small>").append(apptDisplay).append("</div>")
                               .append("<div style='display:flex; gap:6px;'>").append(fileDisplay)
                               .append("<form action='/deleteReport' method='post' style='margin:0;' onsubmit=\"return confirm('Delete this report?');\">")
                               .append("<input type='hidden' name='id' value='").append(escapeHtml(p.id)).append("'>")
                               .append("<input type='hidden' name='index' value='").append(i).append("'>")
                               .append("<button type='submit' class='btn-sm btn-del'>Delete</button>")
                               .append("</form></div></div>")
                               .append(renderLabTable(r.result, r.healthScore))
                               .append("</div>");
                }
            }
            recordsHtml.append("</div></div>");
        }

        String clearBtn = search.isEmpty() ? "" : "<a class='btn-clear' href='/'>Clear</a>";
        String bodyContent = recordsHtml.length() == 0
                ? "<p style='color:gray;'>No matching patient records found.</p>"
                : recordsHtml.toString();

        String apptBanner = appointmentsHtml.length() == 0 ? ""
                : "<div class='appt-box'><h3>Upcoming Appointments</h3>" + appointmentsHtml + "</div>";

        String storageMode = dbConn != null ? "Cloud Database: Connected (Neon PostgreSQL)" : "Local Storage Mode";

        String html = "<!DOCTYPE html><html><head><title>Smart Health Lab Analyzer</title>"
            + "<meta name='viewport' content='width=device-width, initial-scale=1'>"
            + "<script src='https://jsdelivr.net'></script>"
            + "<script src='https://cloudflare.com'></script>"
            + "<style>"
            + "body { font-family: Arial, sans-serif; background: #f0f2f5; margin: 0; padding: 20px; color: #333; }"
            + ".container { max-width: 1150px; margin: auto; }"
            + ".topbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px; flex-wrap: wrap; gap: 10px; }"
            + "h1 { color: #0d6efd; margin: 0; font-size: 24px; }"
            + ".stats { background: white; padding: 8px 16px; border-radius: 20px; font-weight: bold; box-shadow: 0 1px 4px rgba(0,0,0,0.1); font-size: 13px; }"
            + ".appt-box { background: #fff8e6; border-left: 5px solid #ffc107; padding: 14px 18px; border-radius: 8px; margin-bottom: 20px; box-shadow: 0 2px 6px rgba(0,0,0,0.06); }"
            + ".appt-box h3 { margin: 0 0 8px 0; color: #856404; font-size: 16px; }"
            + ".appt-item { padding: 4px 0; font-size: 14px; border-bottom: 1px dashed #ffe082; }"
            + ".grid { display: flex; gap: 20px; margin-bottom: 25px; flex-wrap: wrap; }"
            + ".box { background: white; padding: 20px; border-radius: 10px; flex: 1; min-width: 310px; box-shadow: 0 2px 8px rgba(0,0,0,0.08); }"
            + ".box-wide { flex: 1.6; min-width: 340px; }"
            + ".box h3 { margin-top: 0; color: #212529; }"
            + ".scan-zone { background: #e8f4fd; border: 2px dashed #0d6efd; padding: 12px; border-radius: 8px; margin-bottom: 12px; }"
            + ".scan-status { font-size: 12.5px; font-weight: bold; color: #084298; margin-top: 6px; }"
            + ".raw-text-box { display: none; margin-top: 8px; }"
            + ".raw-text-box textarea { width: 100%; height: 80px; font-size: 11px; font-family: Consolas, monospace; border: 1px solid #b6d4fe; border-radius: 4px; padding: 6px; box-sizing: border-box; }"
            + ".score-card { background: #f8f9fa; border: 2px solid #0d6efd; border-radius: 8px; padding: 10px 14px; margin: 10px 0; display: flex; justify-content: space-between; align-items: center; }"
            + ".score-num { font-size: 22px; font-weight: bold; color: #0d6efd; }"
            + "label { font-size: 12px; font-weight: bold; color: #555; display: block; margin-top: 6px; }"
            + "input, select { width: 100%; padding: 8px; margin: 4px 0 8px 0; box-sizing: border-box; border-radius: 6px; border: 1px solid #ccc; font-size: 13.5px; }"
            + ".row-inputs { display: flex; gap: 6px; align-items: center; margin-bottom: 6px; flex-wrap: wrap; }"
            + ".row-inputs input, .row-inputs select { margin: 0; padding: 6px; font-size: 12.5px; }"
            + "button.primary { width: 100%; padding: 11px; margin-top: 8px; background: #0d6efd; color: white; border: none; border-radius: 6px; font-weight: bold; cursor: pointer; font-size: 14px; }"
            + "button.green { background: #198754; }"
            + ".btn-add-row { background: #e9ecef; color: #212529; border: 1px solid #ced4da; padding: 6px 12px; border-radius: 5px; font-size: 12px; font-weight: bold; cursor: pointer; margin-bottom: 8px; margin-right: 6px; }"
            + ".btn-demo { background: #6610f2; color: white; border: none; padding: 6px 12px; border-radius: 5px; font-size: 12px; font-weight: bold; cursor: pointer; margin-bottom: 8px; }"
            + ".search-bar { display: flex; gap: 10px; background: white; padding: 14px; border-radius: 10px; margin-bottom: 20px; box-shadow: 0 2px 6px rgba(0,0,0,0.06); }"
Use code with caution.
+ ".search-bar input { margin: 0; flex: 1; }"
+ ".search-bar button, .search-bar a { padding: 10px 18px; border-radius: 6px; border: none; font-weight: bold; cursor: pointer; text-decoration: none; display: inline-flex; align-items: center; }"
+ ".btn-search { background: #212529; color: white; }"
+ ".btn-clear { background: #e9ecef; color: #333; }"
+ ".card { background: white; border-radius: 10px; margin-bottom: 16px; overflow: hidden; box-shadow: 0 2px 8px rgba(0,0,0,0.08); }"
+ ".card-header { background: #212529; color: white; padding: 12px 16px; display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 10px; }"
+ ".badge { background: #dc3545; padding: 2px 8px; border-radius: 12px; font-size: 12px; font-weight: bold; }"
+ ".appt-badge { background: #fff3cd; color: #856404; border: 1px solid #ffeeba; padding: 2px 7px; border-radius: 5px; font-weight: bold; font-size: 12px; }"
+ ".actions { display: flex; gap: 8px; align-items: center; }"
+ ".btn-sm { padding: 5px 10px; border-radius: 5px; font-size: 12px; font-weight: bold; border: none; cursor: pointer; text-decoration: none; display: inline-block; }"
+ ".btn-print { background: #0dcaf0; color: #000; }"
+ ".btn-file { background: #6f42c1; color: white; }"
+ ".btn-del { background: #dc3545; color: white; }"
+ ".card-body { padding: 16px; overflow-x: auto; }"
+ "table.lab-subtable { width: 100%; border-collapse: collapse; margin-top: 6px; background: white; }"
+ "table.lab-subtable th, table.lab-subtable td { border: 1px solid #dee2e6; padding: 7px 10px; text-align: left; font-size: 13px; }"
+ "table.lab-subtable th { background: #f1f3f5; }"
+ ".disclaimer { margin-top: 30px; padding: 14px; background: #e9ecef; border-radius: 8px; font-size: 12px; color: #555; text-align: center; }"
+ ""
+ "Smart Health Lab Analyzer & Score Portal"
+ "Patients: " + database.size() + " | " + storageMode + ""
+ apptBanner
+ ""
+ "  1. Register Person"
+ "    "
+ "      Person ID *"
+ "      "
+ "      Full Name *"
+ "      "
+ "      Age *"
+ "      "
+ "      Blood Group "
+ "      "
+ "      Save Person"
+ "    "
+ "  2. Add Lab Report & Auto Health Score"
+ "    "
+ "      Upload Full Lab Report PDF / Image (Auto-extracts every test row & reference range)"
+ "      "
+ "      Upload PDF/Image to auto-fill test rows, or click Load Sample Demo below."
+ "      Extracted PDF Text:"
+ "    "
+ "    "
+ "      Select Person "
+ "      Choose Patient..." + personOptions + ""
+ "      Report / Package Title "
+ "      "
+ "      "
+ "        Calculated Health Score:
Evaluated automatically from reference ranges"
+ "        -- / 100"
+ "      "
+ "      Lab Test Rows (Test Name | Value | Reference Range | Status)"
+ "      "
+ "      + Add Manual Test Row"
+ "      Load Sample Report (Judge Demo)"
+ "      "
+ "        Doctor / Lab Name "
+ "        Doctor Phone (Optional)"
+ "        Next Appointment (Optional)"
+ "      "
+ "      Save Lab Report & Health Score"
+ "    "
+ ""
+ ""
+ "  "
+ "  Search"
+ clearBtn
+ ""
+ "Patient Health Records (" + matchCount + ")"
+ bodyContent
+ "Medical Disclaimer: This Smart Health Lab Analyzer is an educational and personal record-tracking tool. Automated reference range statuses and Health Scores are for informational organization only and do not constitute medical diagnosis or professional healthcare advice. Always consult a qualified physician."
+ ""
+ ""
+ "if (window.pdfjsLib) { pdfjsLib.GlobalWorkerOptions.workerSrc = 'cloudflare.com'; }"
+ "document.getElementById('r_file').addEventListener('change', autoScanFile);"
+ "document.getElementById('reportForm').addEventListener('submit', submitReport);"
+ "document.getElementById('btn_add_manual').addEventListener('click', function() { addLabRow('', '', '', 'Perfect'); });"
+ "document.getElementById('btn_load_demo').addEventListener('click', function() {"
+ "  document.getElementById('r_test').value = 'Comprehensive Full Body Blood Panel (Demo)';"
+ "  document.getElementById('r_doctor').value = 'Dr. A. Sen (City Diagnostics)';"
+ "  document.getElementById('r_phone').value = '+91 9830012345';"
+ "  const cont = document.getElementById('lab_rows_container'); cont.innerHTML = '';"
+ "  addLabRow('Hemoglobin (Hb)', '14.2 g/dL', '13.0 - 17.0', '');"
+ "  addLabRow('HbA1c (Glycated Hemoglobin)', '5.4 %', '4.0 - 5.6', '');"
+ "  addLabRow('Total Cholesterol', '188 mg/dL', '< 200', '');"
+ "  addLabRow('Vitamin D (25-OH)', '22.5 ng/mL', '30.0 - 100.0', '');"
+ "  addLabRow('TSH (Thyroid)', '2.6 uIU/mL', '0.4 - 4.2', '');"
+ "  document.getElementById('scan_status').innerText = 'Sample demo report loaded! Select or register a patient to save.';"
+ "});"
+ "addLabRow('', '', '', 'Perfect');"
+ "function evaluateStatus(valStr, refStr) {"
+ "  const vMatch = String(valStr).match(new RegExp('-?[0-9]+(?:\.[0-9]+)?'));"
+ "  if (!vMatch) return 'Good';"
+ "  const val = parseFloat(vMatch[0]);"
+ "  const rangeMatch = String(refStr).match(new RegExp('([0-9]+(?:\.[0-9]+)?)\s(?:-|to)\s([0-9]+(?:\.[0-9]+)?)', 'i'));"
+ "  if (rangeMatch) {"
+ "    const min = parseFloat(rangeMatch[1]); const max = parseFloat(rangeMatch[2]);"
+ "    if (max > min) {"
+ "      const span = max - min;"
+ "      if (val >= min && val <= max) { return (Math.min(val - min, max - val) >= span * 0.15) ? 'Perfect' : 'Good'; }"
+ "      const dev = val < min ? (min - val) / span : (val - max) / span;"
+ "      return dev <= 0.25 ? 'Need Improvement' : 'Bad';"
+ "    }"
+ "  }"
+ "  const ltMatch = String(refStr).match(new RegExp('(?:<|<=|below|less than|up to|upto)\s([0-9]+(?:\.[0-9]+)?)', 'i'));"
+ "  if (ltMatch) { const max = parseFloat(ltMatch[1]); return val <= max * 0.8 ? 'Perfect' : val <= max ? 'Good' : val <= max * 1.25 ? 'Need Improvement' : 'Bad'; }"
+ "  const gtMatch = String(refStr).match(new RegExp('(?:>|>=|above|greater than)\s([0-9]+(?:\.[0-9]+)?)', 'i'));"
+ "  if (gtMatch) { const min = parseFloat(gtMatch[1]); return val >= min * 1.2 ? 'Perfect' : val >= min ? 'Good' : val >= min * 0.8 ? 'Need Improvement' : 'Bad'; }"
+ "  return 'Good';"
+ "}"
+ "function addLabRow(testName, valStr, refStr, statusOverride) {"
+ "  const container = document.getElementById('lab_rows_container');"
+ "  const div = document.createElement('div');"
+ "  div.className = 'row-inputs';"
+ "  const autoStatus = statusOverride || evaluateStatus(valStr, refStr);"
+ "  const inpName = document.createElement('input'); inpName.className = 't-name'; inpName.style.flex = '2'; inpName.placeholder = 'Test Name'; inpName.value = testName || '';"
+ "  const inpVal = document.createElement('input'); inpVal.className = 't-val'; inpVal.style.flex = '1.2'; inpVal.placeholder = 'Value'; inpVal.value = valStr || '';"
+ "  const inpRef = document.createElement('input'); inpRef.className = 't-ref'; inpRef.style.flex = '1.3'; inpRef.placeholder = 'Ref Range'; inpRef.value = refStr || '';"
+ "  const selStat = document.createElement('select'); selStat.className = 't-stat'; selStat.style.flex = '1.2';"
+ "  ['Perfect', 'Good', 'Need Improvement', 'Bad'].forEach(function(optVal) {"
+ "    const o = document.createElement('option'); o.value = optVal; o.text = optVal;"
+ "    if (optVal === autoStatus) o.selected = true; selStat.appendChild(o);"
+ "  });"
+ "  const btnDel = document.createElement('button'); btnDel.type = 'button'; btnDel.innerText = 'X';"
+ "  btnDel.style.cssText = 'background:#dc3545;color:white;border:none;border-radius:4px;padding:6px 9px;cursor:pointer;';"
+ "  inpVal.addEventListener('input', function() { if (inpVal.value && inpRef.value) selStat.value = evaluateStatus(inpVal.value, inpRef.value); recalcScore(); });"
+ "  inpRef.addEventListener('input', function() { if (inpVal.value && inpRef.value) selStat.value = evaluateStatus(inpVal.value, inpRef.value); recalcScore(); });"
+ "  selStat.addEventListener('change', recalcScore);"
+ "  btnDel.addEventListener('click', function() { div.remove(); recalcScore(); });"
+ "  div.appendChild(inpName); div.appendChild(inpVal); div.appendChild(inpRef); div.appendChild(selStat); div.appendChild(btnDel);"
+ "  container.appendChild(div); recalcScore();"
+ "}"
+ "function recalcScore() {"
+ "  const rows = document.querySelectorAll('#lab_rows_container .row-inputs');"
+ "  let totalPts = 0, count = 0;"
+ "  rows.forEach(function(r) {"
+ "    const name = r.querySelector('.t-name').value.trim(); const val = r.querySelector('.t-val').value.trim();"
+ "    if (!name && !val) return;"
+ "    const st = r.querySelector('.t-stat').value; count++;"
+ "    totalPts += (st === 'Perfect') ? 100 : (st === 'Good') ? 80 : (st === 'Need Improvement') ? 50 : 20;"
+ "  });"
+ "  const disp = document.getElementById('score_display'); const desc = document.getElementById('score_desc');"
+ "  if (count === 0) { disp.innerText = '-- / 100'; desc.innerText = 'Add or upload test values to compute score'; return 0; }"
+ "  const score = Math.round(totalPts / count);"
+ "  const verdict = score >= 85 ? 'Perfect Health Profile' : score >= 65 ? 'Good Overall' : score >= 45 ? 'Needs Improvement' : 'Needs Medical Attention';"
+ "  disp.innerText = score + ' / 100';"
+ "  disp.style.color = score >= 85 ? '#198754' : score >= 65 ? '#0d6efd' : score >= 45 ? '#fd7e14' : '#dc3545';"
+ "  desc.innerText = verdict + ' (Based on ' + count + ' lab parameters)';"
+ "  return score;"
+ "}"
+ "async function autoScanFile(e) {"
+ "  const file = e.target.files[0]; if (!file) return;"
+ "  const status = document.getElementById('scan_status');"
+ "  status.innerText = 'Reading all pages & analyzing lab rows... Please wait.';"
+ "  let fullText = ''; let structuredLines = [];"
+ "  try {"
+ "    if (file.type === 'application/pdf') {"
+ "      const arrayBuffer = await file.arrayBuffer();"
+ "      const pdf = await pdfjsLib.getDocument({ data: arrayBuffer }).promise;"
+ "      for (let pNum = 1; pNum <= pdf.numPages; pNum++) {"
+ "        status.innerText = 'Scanning PDF page ' + pNum + ' of ' + pdf.numPages + '...';"
+ "        const page = await pdf.getPage(pNum);"
+ "        const content = await page.getTextContent();"
+ "        let lineMap = {};"
+ "        content.items.forEach(function(item) {"
+ "          const str = item.str.trim(); if (!str) return;"
+ "          const y = Math.round(item.transform[5] / 6) * 6;"
+ "          if (!lineMap[y]) lineMap[y] = [];"
+ "          lineMap[y].push({ x: item.transform[4], text: str });"
+ "        });"
+ "        const ys = Object.keys(lineMap).map(Number).sort(function(a, b) { return b - a; });"
+ "        structuredLines.push('--- PAGE ' + pNum + ' ---');"
+ "        ys.forEach(function(y) {"
+ "          lineMap[y].sort(function(a, b) { return a.x - b.x; });"
+ "          structuredLines.push(lineMap[y].map(function(i) { return i.text; }).join('  '));"
+ "        });"
+ "      }"
+ "      fullText = structuredLines.join('\n');"
+ "    }"
+ "    if (fullText.replace(new RegExp('--- PAGE [0-9]+ ---', 'g'), '').trim().length < 30 && window.Tesseract) {"
+ "      status.innerText = 'Running OCR text recognition on image...';"
+ "      const worker = await Tesseract.createWorker('eng');"
+ "      const res = await worker.recognize(file);"
+ "      await worker.terminate();"
+ "      fullText = res.data.text;"
+ "    }"
+ "    document.getElementById('raw_box').style.display = 'block';"
+ "    document.getElementById('raw_text').value = fullText;"
+ "    parseAndFillFields(fullText);"
+ "  } catch (err) { status.innerText = 'Could not auto-read file. Please enter values manually.'; }"
+ "}"
+ "function parseAndFillFields(rawText) {"
+ "  const status = document.getElementById('scan_status');"
+ "  const cleanText = rawText.replace(new RegExp('(?<=\\b[A-Za-z]) (?=[A-Za-z]\\b)', 'g'), '');"
+ "  const lines = cleanText.split(new RegExp('\\r?\\n')).map(function(l) { return l.trim(); }).filter(Boolean);"
+ "  const docMatch = cleanText.match(new RegExp('(?:Dr\\.?|Doctor)\\s+([A-Z][a-zA-Z\\.\\s]{2,28})'));"
+ "  const labMatch = cleanText.match(new RegExp('\\b(Healthians|Dr\\.?\\sLal\\sPathLabs|Apollo\\sDiagnostics|Thyrocare|Metropolis|SRL\\sDiagnostics|Redcliffe\\sLabs|Suburban\\sDiagnostics)\\b', 'i'));"
+ "  if (docMatch && !document.getElementById('r_doctor').value) document.getElementById('r_doctor').value = 'Dr. ' + docMatch[1].trim();"
+ "  else if (labMatch && !document.getElementById('r_doctor').value) document.getElementById('r_doctor').value = labMatch[1].trim();"
+ "  const phoneMatch = cleanText.match(new RegExp('(?:\\+91[\\s-]?)?[6-9][0-9]{9}'));"
+ "  if (phoneMatch && !document.getElementById('r_phone').value) document.getElementById('r_phone').value = phoneMatch[0].trim();"
+ "  const patSelect = document.getElementById('r_id');"
+ "  const lowerFull = cleanText.toLowerCase();"
+ "  for (let i = 0; i < patSelect.options.length; i++) {"
+ "    const opt = patSelect.options[i]; if (!opt.value) continue;"
+ "    const pName = opt.text.split(' - ').slice(1).join(' - ').trim().toLowerCase();"
+ "    if (pName.length > 2 && lowerFull.includes(pName)) { patSelect.selectedIndex = i; break; }"
+ "  }"
+ "  const pkgRegex = new RegExp('\\b(Complete Blood Count|CBC|Hemogram|Lipid Profile|Thyroid Profile|Liver Function|Kidney Function|Blood Glucose|HbA1c|Vitamin D|Vitamin B12|Urine Routine|Comprehensive Health)\\b', 'gi');"
+ "  const foundPkgs = new Set(); let pm;"
+ "  while ((pm = pkgRegex.exec(cleanText)) !== null) foundPkgs.add(pm[1]);"
+ "  if (foundPkgs.size > 0 && !document.getElementById('r_test').value) document.getElementById('r_test').value = Array.from(foundPkgs).slice(0, 5).join(', ');"
+ "  const extractedRows = []; const seenTests = new Set();"
+ "  const skipWords = new RegExp('^(page|date|time|sample|collected|reported|patient|age|gender|sex|ref|booking|barcode|phone|email|address|www|http|note|method|interpretation|biological|reference|interval|units|test name|observed|value|status|india|credibility|check|smart|report|summary)', 'i');"
+ "  const rangeRegex = new RegExp('([0-9]+(?:\\.[0-9]+)?)\\s*(?:-|to)\\s*([0-9]+(?:\\.[0-9]+)?)', 'i');"
+ "  const compRegex = new RegExp('((?:<|<=|>|>=|below|up to|upto)\\s*[0-9]+(?:\\.[0-9]+)?)', 'i');"
+ "  const unitRegex = new RegExp('(g/dL|mg/dL|ng/mL|pg/mL|uIU/mL|mIU/L|mmol/L|mEq/L|U/L|IU/L|%|cells/cumm|mill/cumm|thou/cumm|fl|pg|sec|mm/hr)', 'i');"
+ "  for (let i = 0; i < lines.length; i++) {"
+ "    const line = lines[i]; if (skipWords.test(line)) continue;"
+ "    const combined = (i + 1 < lines.length && !skipWords.test(lines[i + 1])) ? (line + '  ' + lines[i + 1]) : line;"
+ "    let rMatch = combined.match(rangeRegex) || combined.match(compRegex);"
+ "    if (!rMatch) continue;"
+ "    const refStr = rMatch[0]; const beforeRef = combined.slice(0, rMatch.index).trim();"
+ "    const nameValMatch = beforeRef.match(new RegExp('^([A-Za-z][A-Za-z0-9\\s\\(\\)\\/\\-\\.,]{2,45}?)\\s+([0-9]+(?:\\.[0-9]+)?)\\s*([a-zA-Z/%\\^0-9\\.]*)$'));"
+ "    if (nameValMatch) {"
+ "      let tName = nameValMatch[1].replace(new RegExp('[:\\-]+$'), '').trim();"
+ "      let valNum = nameValMatch[2]; let unit = nameValMatch[3] || '';"
+ "      if (!unit) { const uM = combined.match(unitRegex); if (uM) unit = uM[1]; }"
+ "      if (tName.length >= 3 && !skipWords.test(tName) && !seenTests.has(tName.toLowerCase())) {"
+ "        seenTests.add(tName.toLowerCase());"
+ "        extractedRows.push({ name: tName, val: (valNum + ' ' + unit).trim(), ref: refStr });"
+ "      }"
+ "    }"
+ "  }"
+ "  if (extractedRows.length > 0) {"
+ "    const cont = document.getElementById('lab_rows_container'); cont.innerHTML = '';"
+ "    extractedRows.slice(0, 25).forEach(function(item) { addLabRow(item.name, item.val, item.ref, ''); });"
+ "    status.innerText = 'Auto-fill complete! Extracted ' + extractedRows.length + ' lab test rows & calculated Health Score.';"
+ "  } else {"
+ "    status.innerText = 'Text extracted! Click Load Sample Report (Judge Demo) or add test rows manually below.';"
+ "  }"
+ "}"
+ "async function submitReport(e) {"
+ "  e.preventDefault();"
+ "  const btn = document.getElementById('r_btn'); btn.disabled = true; btn.innerText = 'Saving to Cloud...';"
+ "  const rowDivs = document.querySelectorAll('#lab_rows_container .row-inputs');"
+ "  const structuredList = [];"
+ "  rowDivs.forEach(function(r) {"
+ "    const n = r.querySelector('.t-name').value.trim(); const v = r.querySelector('.t-val').value.trim();"
+ "    const rf = r.querySelector('.t-ref').value.trim(); const st = r.querySelector('.t-stat').value;"
+ "    if (n || v) structuredList.push((n || 'Test') + '::' + (v || '-') + '::' + (rf || '-') + '::' + st);"
+ "  });"
+ "  const score = recalcScore();"
+ "  const fileInput = document.getElementById('r_file');"
+ "  let fileName = '', fileData = '';"
+ "  if (fileInput.files.length > 0) {"
+ "    const file = fileInput.files[0]; fileName = file.name;"
+ "    fileData = await new Promise(function(resolve) {"
+ "      const reader = new FileReader(); reader.onload = function() { resolve(reader.result.split(',')[1]); }; reader.readAsDataURL(file);"
+ "    });"
+ "  }"
+ "  const params = new URLSearchParams();"
+ "  params.append('id', document.getElementById('r_id').value);"
+ "  params.append('test', document.getElementById('r_test').value);"
+ "  params.append('result', structuredList.join('\n'));"
+ "  params.append('doctor', document.getElementById('r_doctor').value);"
+ "  params.append('phone', document.getElementById('r_phone').value);"
+ "  params.append('appt', document.getElementById('r_appt').value);"
+ "  params.append('score', String(score));"
+ "  params.append('fileName', fileName);"
+ "  params.append('fileData', fileData);"
+ "  await fetch('/addReport', { method: 'POST', body: params });"
+ "  window.location.href = '/';"
+ "}"
+ "";
sendHtml(exchange, html);
}
private static void handlePrintReport(HttpExchange exchange) throws IOException {
Map<String, String> queryParams = parseQuery(exchange.getRequestURI().getRawQuery());
String id = queryParams.get("id");
Person p = database.get(id);
if (p == null) {
sendHtml(exchange, "Patient not found.");
return;
}
StringBuilder content = new StringBuilder();
if (p.reports.isEmpty()) {
content.append("No diagnostic reports recorded.");
} else {
for (HealthReport r : p.reports) {
String docInfo = escapeHtml(r.doctor) + (r.doctorPhone.isEmpty() ? "" : " (Ph: " + escapeHtml(r.doctorPhone) + ")");
String apptInfo = r.nextAppointment.isEmpty() ? "" : " | Next Appt: " + escapeHtml(r.nextAppointment);
content.append("")
.append("").append(escapeHtml(r.testName))
.append(" — Date: ").append(escapeHtml(r.date))
.append(" | Dr/Lab: ").append(docInfo).append(apptInfo).append("")
.append(renderLabTable(r.result, r.healthScore))
.append("");
}
}
String printHtml = "Medical Report - " + escapeHtml(p.name) + ""
+ ""
+ "body { font-family: Arial, sans-serif; padding: 40px; max-width: 850px; margin: auto; color: #222; }"
+ ".header { border-bottom: 3px solid #0d6efd; padding-bottom: 15px; margin-bottom: 20px; display: flex; justify-content: space-between; align-items: center; }"
+ ".header h1 { margin: 0; color: #0d6efd; font-size: 24px; }"
+ ".patient-box { background: #f8f9fa; border: 1px solid #ddd; padding: 15px; border-radius: 6px; margin-bottom: 25px; display: flex; justify-content: space-between; }"
+ "table.lab-subtable { width: 100%; border-collapse: collapse; }"
+ "table.lab-subtable th, table.lab-subtable td { border: 1px solid #ccc; padding: 8px; text-align: left; font-size: 13px; }"
+ "table.lab-subtable th { background: #0d6efd; color: white; }"
+ ".footer { border-top: 1px solid #ccc; padding-top: 12px; font-size: 12px; color: #666; display: flex; justify-content: space-between; margin-top: 25px; }"
+ ".print-btn { background: #198754; color: white; border: none; padding: 10px 20px; font-size: 15px; border-radius: 5px; cursor: pointer; margin-bottom: 20px; }"
+ "@media print { .print-btn { display: none; } body { padding: 0; } }"
+ ""
+ "Print or Save as PDF"
+ "CLINICAL HEALTH & LAB ANALYSISOfficial Patient Diagnostic & Health Score Summary"
+ "Generated: " + LocalDate.now() + ""
+ ""
+ "  Patient Name: " + escapeHtml(p.name) + "
Patient ID: " + escapeHtml(p.id) + ""
+ "  Age: " + p.age + " Years
Blood Group: " + escapeHtml(p.bloodGroup) + ""
+ ""
+ content
+ "Generated via Smart Health Lab AnalyzerAuthorized Signature: ______________________"
+ "";
sendHtml(exchange, printHtml);
}
private static void handleAddPerson(HttpExchange exchange) throws IOException {
if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
Map<String, String> params = parseForm(exchange);
String id = params.get("id").trim();
String name = params.get("name").trim();
int age = Integer.parseInt(params.get("age").trim());
String blood = params.get("blood").trim();
database.put(id, new Person(id, name, age, blood));
if (dbConn != null) {
try (PreparedStatement ps = dbConn.prepareStatement("INSERT INTO persons (id, name, age, blood_group) VALUES (?, ?, ?, ?) ON CONFLICT (id) DO UPDATE SET name=EXCLUDED.name, age=EXCLUDED.age, blood_group=EXCLUDED.blood_group")) {
ps.setString(1, id); ps.setString(2, name); ps.setInt(3, age); ps.setString(4, blood);
ps.executeUpdate();
} catch (SQLException e) { e.printStackTrace(); }
} else {
saveToFile();
}
}
redirectHome(exchange);
}
private static void handleAddReport(HttpExchange exchange) throws IOException {
if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
Map<String, String> params = parseForm(exchange);
Person p = database.get(params.get("id"));
if (p != null) {
String savedFileName = "";
String origName = params.getOrDefault("fileName", "").trim();
String base64Data = params.getOrDefault("fileData", "").trim();
if (!origName.isEmpty() && !base64Data.isEmpty()) {
String safeName = System.currentTimeMillis() + "" + origName.replaceAll("[^a-zA-Z0-9.-]", "_");
byte[] fileBytes = Base64.getDecoder().decode(base64Data);
Files.write(Paths.get(UPLOAD_DIR, safeName), fileBytes);
savedFileName = safeName;
}
int score = 0;
try { score = Integer.parseInt(params.getOrDefault("score", "0").trim()); } catch (Exception ignored) {}
HealthReport rep = new HealthReport(
params.getOrDefault("test", "").trim(),
params.getOrDefault("result", "").trim(),
params.getOrDefault("doctor", "").trim(),
params.getOrDefault("phone", "").trim(),
params.getOrDefault("appt", "").trim(),
savedFileName,
score
);
p.reports.add(rep);
if (dbConn != null) {
try (PreparedStatement ps = dbConn.prepareStatement("INSERT INTO reports (person_id, r_date, test_name, result, doctor, doctor_phone, next_appt, file_name, file_data, health_score) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
ps.setString(1, p.id); ps.setString(2, rep.date); ps.setString(3, rep.testName);
ps.setString(4, rep.result); ps.setString(5, rep.doctor); ps.setString(6, rep.doctorPhone);
ps.setString(7, rep.nextAppointment); ps.setString(8, savedFileName);
ps.setString(9, base64Data); ps.setInt(10, score);
ps.executeUpdate();
} catch (SQLException e) { e.printStackTrace(); }
} else {
saveToFile();
}
}
}
sendHtml(exchange, "OK");
}
private static void handleServeFile(HttpExchange exchange) throws IOException {
String path = exchange.getRequestURI().getPath();
String fileName = path.replaceFirst("^/uploads/", "");
if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\")) {
exchange.sendResponseHeaders(403, -1);
return;
}
File file = new File(UPLOAD_DIR, fileName);
if (!file.exists()) {
exchange.sendResponseHeaders(404, -1);
return;
}
String lower = fileName.toLowerCase();
String contentType = lower.endsWith(".pdf") ? "application/pdf"
: lower.endsWith(".png") ? "image/png" : "image/jpeg";
exchange.getResponseHeaders().set("Content-Type", contentType);
byte[] bytes = Files.readAllBytes(file.toPath());
exchange.sendResponseHeaders(200, bytes.length);
try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
}
private static void handleDeletePerson(HttpExchange exchange) throws IOException {
if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
Map<String, String> params = parseForm(exchange);
String id = params.get("id");
Person removed = database.remove(id);
if (removed != null) {
for (HealthReport r : removed.reports) {
if (!r.fileName.isEmpty()) new File(UPLOAD_DIR, r.fileName).delete();
}
}
if (dbConn != null) {
try (PreparedStatement ps = dbConn.prepareStatement("DELETE FROM persons WHERE id = ?")) {
ps.setString(1, id); ps.executeUpdate();
} catch (SQLException e) { e.printStackTrace(); }
} else {
saveToFile();
}
}
redirectHome(exchange);
}
private static void handleDeleteReport(HttpExchange exchange) throws IOException {
if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
Map<String, String> params = parseForm(exchange);
Person p = database.get(params.get("id"));
int index = Integer.parseInt(params.get("index"));
if (p != null && index >= 0 && index < p.reports.size()) {
HealthReport r = p.reports.remove(index);
if (!r.fileName.isEmpty()) new File(UPLOAD_DIR, r.fileName).delete();
if (dbConn != null) {
try (PreparedStatement ps = dbConn.prepareStatement("DELETE FROM reports WHERE person_id = ? AND test_name = ? AND r_date = ?")) {
ps.setString(1, p.id); ps.setString(2, r.testName); ps.setString(3, r.date);
ps.executeUpdate();
} catch (SQLException e) { e.printStackTrace(); }
} else {
saveToFile();
}
}
}
redirectHome(exchange);
}
private static void sendHtml(HttpExchange exchange, String html) throws IOException {
byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
exchange.sendResponseHeaders(200, bytes.length);
try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
}
private static Map<String, String> parseForm(HttpExchange exchange) throws IOException {
String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
return parseQuery(body);
}
private static Map<String, String> parseQuery(String raw) {
Map<String, String> map = new HashMap<>();
if (raw == null || raw.isEmpty()) return map;
for (String pair : raw.split("&")) {
String[] kv = pair.split("=", 2);
if (kv.length == 2) {
map.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8),
URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
}
}
return map;
}
private static String escapeHtml(String s) {
if (s == null) return "";
return s.replace("&", "&").replace("<", "<").replace(">", ">")
.replace(""", """).replace("'", "'");
}
private static void redirectHome(HttpExchange exchange) throws IOException {
exchange.getResponseHeaders().set("Location", "/");
exchange.sendResponseHeaders(302, -1);
}
private static void saveToFile() {
try (PrintWriter out = new PrintWriter(new FileWriter(DATA_FILE))) {
for (Person p : database.values()) {
out.println("PERSON|" + sanitize(p.id) + "|" + sanitize(p.name) + "|" + p.age + "|" + sanitize(p.bloodGroup));
for (HealthReport r : p.reports) {
String encodedResult = Base64.getEncoder().encodeToString(r.result.getBytes(StandardCharsets.UTF_8));
out.println("REPORT|" + sanitize(p.id) + "|" + sanitize(r.date) + "|" + sanitize(r.testName)
+ "|" + encodedResult + "|" + sanitize(r.doctor) + "|" + sanitize(r.doctorPhone)
+ "|" + sanitize(r.nextAppointment) + "|" + sanitize(r.fileName) + "|" + r.healthScore);
}
}
} catch (IOException ignored) {}
}
private static String sanitize(String s) {
return s == null ? "" : s.replace("|", "/").replace("\n", " ").replace("\r", "");
}
private static void loadFromFile() {
File file = new File(DATA_FILE);
if (!file.exists()) return;
try (BufferedReader br = new BufferedReader(new FileReader(file))) {
String line;
while ((line = br.readLine()) != null) {
String[] parts = line.split("\|", -1);
if (parts.length >= 5 && parts[0].equals("PERSON")) {
database.put(parts[1], new Person(parts[1], parts[2], Integer.parseInt(parts[3]), parts[4]));
} else if (parts.length >= 6 && parts[0].equals("REPORT") && database.containsKey(parts[1])) {
String decodedResult = parts[4];
try { decodedResult = new String(Base64.getDecoder().decode(parts[4]), StandardCharsets.UTF_8); } catch (Exception ignored) {}
String phone = parts.length > 6 ? parts[6] : "";
String appt = parts.length > 7 ? parts[7] : "";
String fName = parts.length > 8 ? parts[8] : "";
int score = 0;
if (parts.length > 9) { try { score = Integer.parseInt(parts[9]); } catch (Exception ignored) {} }
HealthReport r = new HealthReport(parts[3], decodedResult, parts[5], phone, appt, fName, score);
r.date = parts[2];
database.get(parts[1]).reports.add(r);
}
}
} catch (IOException ignored) {}
}
}