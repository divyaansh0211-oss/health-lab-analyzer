import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.sql.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.security.MessageDigest;
import java.util.concurrent.ConcurrentHashMap;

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
        String id, name, bloodGroup, ownerId;
        int age;
        List<HealthReport> reports = new ArrayList<>();
        Person(String id, String name, int age, String bloodGroup, String ownerId) {
            this.id = id;
            this.name = name;
            this.age = age;
            this.bloodGroup = bloodGroup;
            this.ownerId = ownerId;
        }

    }

    private static Map<String, Person> database = new LinkedHashMap<>();
    private static Map<String, String> users = new ConcurrentHashMap<>();
    private static Map<String, String> sessions = new ConcurrentHashMap<>();
    private static final String DATA_FILE = "health_records.txt";
    private static final String UPLOAD_DIR = "uploads";
    private static Connection dbConn = null;

     public static void main(String[] args) throws Exception {
        new File(UPLOAD_DIR).mkdirs();
             private static void handleManifest(HttpExchange exchange) throws IOException {
        String json = "{\"name\":\"Smart Health Lab Analyzer\",\"short_name\":\"Health Analyzer\",\"description\":\"AI-assisted blood test PDF analyzer and Auto Health Score portal.\",\"start_url\":\"/\",\"display\":\"standalone\",\"background_color\":\"#f0f2f5\",\"theme_color\":\"#0d6efd\",\"icons\":[{\"src\":\"/icon.svg\",\"sizes\":\"512x512\",\"type\":\"image/svg+xml\",\"purpose\":\"any maskable\"}]}";
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/manifest+json; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
    }

    private static void handleServiceWorker(HttpExchange exchange) throws IOException {
        String js = "self.addEventListener('install', e => self.skipWaiting()); self.addEventListener('fetch', e => e.respondWith(fetch(e.request)));";
        byte[] bytes = js.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/javascript; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
    }

    private static void handleIcon(HttpExchange exchange) throws IOException {
        String svg = "<svg xmlns='http://w3.org' viewBox='0 0 512 512'><rect width='512' height='512' rx='100' fill='#0d6efd'/><path d='M226 112h60v114h114v60H286v114h-60V286H112v-60h114z' fill='white'/></svg>";
        byte[] bytes = svg.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "image/svg+xml");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
    }
        initStorage();

        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        server.createContext("/", HealthWebServer::handleHome);
        server.createContext("/addPerson", HealthWebServer::handleAddPerson);
        server.createContext("/addReport", HealthWebServer::handleAddReport);
        server.createContext("/deletePerson", HealthWebServer::handleDeletePerson);
        server.createContext("/deleteReport", HealthWebServer::handleDeleteReport);
                 server.createContext("/login", HealthWebServer::handleLogin);
        server.createContext("/signup", HealthWebServer::handleSignup);
        server.createContext("/logout", HealthWebServer::handleLogout);
                 server.createContext("/manifest.json", HealthWebServer::handleManifest);
        server.createContext("/sw.js", HealthWebServer::handleServiceWorker);
        server.createContext("/icon.svg", HealthWebServer::handleIcon);
        server.createContext("/print", HealthWebServer::handlePrintReport);
        server.createContext("/uploads", HealthWebServer::handleServeFile);
        server.setExecutor(null);
        server.start();

        System.out.println("====================================================");
        System.out.println("AI LAB ANALYZER & HEALTH SCORE PORTAL RUNNING:");
        System.out.println("http://localhost:8080");
        System.out.println("====================================================");
    }
       private static void initStorage() {
        String rawDbUrl = System.getenv("DATABASE_URL");
        if (rawDbUrl != null && !rawDbUrl.trim().isEmpty()) {
            try {
                URI uri = new URI(rawDbUrl.replaceFirst("^postgres://", "postgresql://"));
                String[] userInfo = uri.getUserInfo().split(":");
                String jdbcUrl = "jdbc:postgresql://" + uri.getHost() + (uri.getPort() > 0 ? ":" + uri.getPort() : "") + uri.getPath() + "?sslmode=require";
                dbConn = DriverManager.getConnection(jdbcUrl, userInfo[0], userInfo[1]);
                try (Statement st = dbConn.createStatement()) {
                    st.execute("CREATE TABLE IF NOT EXISTS users (user_id VARCHAR(64) PRIMARY KEY, pass_hash VARCHAR(128))");
                    st.execute("CREATE TABLE IF NOT EXISTS persons (id VARCHAR(64), owner_id VARCHAR(64), name VARCHAR(255), age INT, blood_group VARCHAR(32), PRIMARY KEY (owner_id, id))");
                    st.execute("ALTER TABLE persons ADD COLUMN IF NOT EXISTS owner_id VARCHAR(64) DEFAULT 'admin'");
                    st.execute("CREATE TABLE IF NOT EXISTS reports (id SERIAL PRIMARY KEY, owner_id VARCHAR(64), person_id VARCHAR(64), r_date VARCHAR(32), test_name TEXT, result TEXT, doctor VARCHAR(255), doctor_phone VARCHAR(64), next_appt VARCHAR(32), file_name VARCHAR(255), file_data TEXT, health_score INT)");
                    st.execute("ALTER TABLE reports ADD COLUMN IF NOT EXISTS owner_id VARCHAR(64) DEFAULT 'admin'");
                }
                loadFromPostgres();
                System.out.println("Connected to Neon PostgreSQL Multi-User Cloud Storage!");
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
        users.clear();
        try (Statement st = dbConn.createStatement(); ResultSet rs = st.executeQuery("SELECT user_id, pass_hash FROM users")) {
            while (rs.next()) {
                users.put(rs.getString("user_id"), rs.getString("pass_hash"));
            }
        }
        try (Statement st = dbConn.createStatement(); ResultSet rs = st.executeQuery("SELECT id, owner_id, name, age, blood_group FROM persons")) {
            while (rs.next()) {
                String owner = rs.getString("owner_id");
                if (owner == null || owner.isEmpty()) owner = "admin";
                String id = rs.getString("id");
                database.put(owner + "::" + id, new Person(id, rs.getString("name"), rs.getInt("age"), rs.getString("blood_group"), owner));
            }
        }
        try (Statement st = dbConn.createStatement(); ResultSet rs = st.executeQuery("SELECT * FROM reports ORDER BY id ASC")) {
            while (rs.next()) {
                String owner = rs.getString("owner_id");
                if (owner == null || owner.isEmpty()) owner = "admin";
                Person p = database.get(owner + "::" + rs.getString("person_id"));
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

    private static String hashPassword(String pass) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(pass.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (Exception e) { return String.valueOf(pass.hashCode()); }
    }

    private static String getLoggedInUser(HttpExchange exchange) {
        String cookie = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookie == null) return null;
        for (String part : cookie.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && "health_sid".equals(kv[0])) {
                return sessions.get(kv[1]);
            }
        }
        return null;
    }

    private static void createSessionAndRedirect(HttpExchange exchange, String userId) throws IOException {
        String sid = UUID.randomUUID().toString();
        sessions.put(sid, userId);
        exchange.getResponseHeaders().add("Set-Cookie", "health_sid=" + sid + "; Path=/; HttpOnly; Max-Age=86400");
        redirectHome(exchange);
    }

    private static void handleSignup(HttpExchange exchange) throws IOException {
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, String> params = parseForm(exchange);
            String userId = params.getOrDefault("userId", "").trim().toLowerCase();
            String pass = params.getOrDefault("password", "").trim();
            if (userId.length() < 3 || pass.length() < 4) {
                sendAuthPage(exchange, "User ID must be 3+ chars and Password 4+ chars.");
                return;
            }
            if (users.containsKey(userId)) {
                sendAuthPage(exchange, "User ID '" + escapeHtml(userId) + "' is already taken. Choose another.");
                return;
            }
            String hashed = hashPassword(pass);
            users.put(userId, hashed);
            if (dbConn != null) {
                try (PreparedStatement ps = dbConn.prepareStatement("INSERT INTO users (user_id, pass_hash) VALUES (?, ?)")) {
                    ps.setString(1, userId); ps.setString(2, hashed); ps.executeUpdate();
                } catch (SQLException e) { e.printStackTrace(); }
            } else { saveToFile(); }
            createSessionAndRedirect(exchange, userId);
            return;
        }
        sendAuthPage(exchange, "");
    }

    private static void handleLogin(HttpExchange exchange) throws IOException {
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, String> params = parseForm(exchange);
            String userId = params.getOrDefault("userId", "").trim().toLowerCase();
            String pass = params.getOrDefault("password", "").trim();
            String storedHash = users.get(userId);
            if (storedHash != null && storedHash.equals(hashPassword(pass))) {
                createSessionAndRedirect(exchange, userId);
                return;
            }
            sendAuthPage(exchange, "Invalid User ID or Password.");
            return;
        }
        sendAuthPage(exchange, "");
    }

    private static void handleLogout(HttpExchange exchange) throws IOException {
        String cookie = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookie != null) {
            for (String part : cookie.split(";")) {
                String[] kv = part.trim().split("=", 2);
                if (kv.length == 2 && "health_sid".equals(kv[0])) sessions.remove(kv[1]);
            }
        }
        exchange.getResponseHeaders().add("Set-Cookie", "health_sid=; Path=/; Max-Age=0");
        exchange.getResponseHeaders().set("Location", "/login");
        exchange.sendResponseHeaders(302, -1);
    }

    private static void sendAuthPage(HttpExchange exchange, String errorMsg) throws IOException {
        String errHtml = errorMsg.isEmpty() ? "" : "<div style='background:#f8d7da;color:#842029;padding:10px;border-radius:6px;margin-bottom:14px;font-size:13px;font-weight:bold;'>" + errorMsg + "</div>";
        String html = "<!DOCTYPE html><html><head><title>Login / Sign Up - Health Lab Analyzer</title>"
            + "<meta name='viewport' content='width=device-width, initial-scale=1'>"
                     + "<link rel='manifest' href='/manifest.json'><script>if('serviceWorker' in navigator){navigator.serviceWorker.register('/sw.js');}</script>"
            + "<style>"
            + "body { font-family: Arial, sans-serif; background: #f0f2f5; margin: 0; padding: 20px; display: flex; justify-content: center; align-items: center; min-height: 100vh; }"
            + ".wrap { max-width: 780px; width: 100%; }"
            + ".header { text-align: center; margin-bottom: 24px; }"
            + ".header h1 { color: #0d6efd; margin: 0 0 6px 0; }"
            + ".header p { color: #555; margin: 0; font-size: 14px; }"
            + ".cards { display: flex; gap: 20px; flex-wrap: wrap; }"
            + ".card { background: white; padding: 24px; border-radius: 12px; box-shadow: 0 4px 12px rgba(0,0,0,0.08); flex: 1; min-width: 280px; }"
            + ".card h3 { margin-top: 0; color: #212529; }"
            + "label { font-size: 12px; font-weight: bold; color: #555; display: block; margin-top: 8px; }"
            + "input { width: 100%; padding: 10px; margin: 4px 0 12px 0; box-sizing: border-box; border-radius: 6px; border: 1px solid #ccc; font-size: 14px; }"
            + "button { width: 100%; padding: 11px; border: none; border-radius: 6px; font-weight: bold; font-size: 14px; cursor: pointer; color: white; background: #0d6efd; }"
            + "button.green { background: #198754; }"
            + ".privacy-note { text-align: center; margin-top: 18px; font-size: 12.5px; color: #666; }"
            + "</style></head><body><div class='wrap'>"
            + "<div class='header'><h1>Smart Health Lab Analyzer</h1><p>Private Health Report & Lab Score Workspace</p></div>"
            + errHtml
            + "<div class='cards'>"
            + "<div class='card'><h3>Login to Your Account</h3>"
            + "<form action='/login' method='post'>"
            + "<label>User ID</label><input name='userId' placeholder='Enter your User ID' required>"
            + "<label>Password</label><input type='password' name='password' placeholder='Enter your Password' required>"
            + "<button type='submit'>Login</button>"
            + "</form></div>"
            + "<div class='card'><h3>Create New Private Account</h3>"
            + "<form action='/signup' method='post'>"
            + "<label>Choose User ID (min 3 characters)</label><input name='userId' placeholder='e.g. rahul123' minlength='3' required>"
            + "<label>Choose Password (min 4 characters)</label><input type='password' name='password' placeholder='Create a strong password' minlength='4' required>"
            + "<button type='submit' class='green'>Create Account &amp; Enter</button>"
            + "</form></div>"
            + "</div>"
            + "<div class='privacy-note'><b>100% Private Data Isolation:</b> Every account has its own isolated database space. Other users cannot view your patients or lab reports.</div>"
            + "</div></body></html>";
sendHtml(exchange, html);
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
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null) { exchange.getResponseHeaders().set("Location", "/login"); exchange.sendResponseHeaders(302, -1); return; }
        Map<String, String> queryParams = parseQuery(exchange.getRequestURI().getRawQuery());
        String search = queryParams.getOrDefault("q", "").trim().toLowerCase();

        StringBuilder personOptions = new StringBuilder();
        StringBuilder recordsHtml = new StringBuilder();
        StringBuilder appointmentsHtml = new StringBuilder();
        int matchCount = 0;
        String todayStr = LocalDate.now().toString();

        for (Person p : database.values()) {
                        if (!currentUser.equals(p.ownerId)) continue;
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

        String html = "<!DOCTYPE html><html><head><title>Smart Health Lab Analyzer</title>"
                     + "<link rel='manifest' href='/manifest.json'><script>if('serviceWorker' in navigator){navigator.serviceWorker.register('/sw.js');}</script>"
            + "<script src='https://cdn.jsdelivr.net/npm/tesseract.js@5/dist/tesseract.min.js'></script>"
            + "<script src='https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.min.js'></script>"
            + "<style>"
            + "body { font-family: Arial, sans-serif; background: #f0f2f5; margin: 0; padding: 20px; color: #333; }"
            + ".container { max-width: 1150px; margin: auto; }"
            + ".topbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px; }"
            + "h1 { color: #0d6efd; margin: 0; font-size: 25px; }"
            + ".stats { background: white; padding: 8px 16px; border-radius: 20px; font-weight: bold; box-shadow: 0 1px 4px rgba(0,0,0,0.1); }"
            + ".appt-box { background: #fff8e6; border-left: 5px solid #ffc107; padding: 14px 18px; border-radius: 8px; margin-bottom: 20px; box-shadow: 0 2px 6px rgba(0,0,0,0.06); }"
            + ".appt-box h3 { margin: 0 0 8px 0; color: #856404; font-size: 16px; }"
            + ".appt-item { padding: 4px 0; font-size: 14px; border-bottom: 1px dashed #ffe082; }"
            + ".grid { display: flex; gap: 20px; margin-bottom: 25px; flex-wrap: wrap; }"
            + ".box { background: white; padding: 20px; border-radius: 10px; flex: 1; min-width: 340px; box-shadow: 0 2px 8px rgba(0,0,0,0.08); }"
            + ".box-wide { flex: 1.6; min-width: 460px; }"
            + ".box h3 { margin-top: 0; color: #212529; }"
            + ".scan-zone { background: #e8f4fd; border: 2px dashed #0d6efd; padding: 12px; border-radius: 8px; margin-bottom: 12px; }"
            + ".scan-status { font-size: 12.5px; font-weight: bold; color: #084298; margin-top: 6px; }"
            + ".raw-text-box { display: none; margin-top: 8px; }"
            + ".raw-text-box textarea { width: 100%; height: 80px; font-size: 11px; font-family: Consolas, monospace; border: 1px solid #b6d4fe; border-radius: 4px; padding: 6px; box-sizing: border-box; }"
            + ".score-card { background: #f8f9fa; border: 2px solid #0d6efd; border-radius: 8px; padding: 10px 14px; margin: 10px 0; display: flex; justify-content: space-between; align-items: center; }"
            + ".score-num { font-size: 22px; font-weight: bold; color: #0d6efd; }"
            + "label { font-size: 12px; font-weight: bold; color: #555; display: block; margin-top: 6px; }"
            + "input, select { width: 100%; padding: 8px; margin: 4px 0 8px 0; box-sizing: border-box; border-radius: 6px; border: 1px solid #ccc; font-size: 13.5px; }"
            + ".row-inputs { display: flex; gap: 6px; align-items: center; margin-bottom: 6px; }"
            + ".row-inputs input, .row-inputs select { margin: 0; padding: 6px; font-size: 12.5px; }"
            + "button.primary { width: 100%; padding: 11px; margin-top: 8px; background: #0d6efd; color: white; border: none; border-radius: 6px; font-weight: bold; cursor: pointer; font-size: 14px; }"
            + "button.green { background: #198754; }"
            + ".btn-add-row { background: #e9ecef; color: #212529; border: 1px solid #ced4da; padding: 5px 10px; border-radius: 5px; font-size: 12px; font-weight: bold; cursor: pointer; margin-bottom: 8px; }"
            + ".search-bar { display: flex; gap: 10px; background: white; padding: 14px; border-radius: 10px; margin-bottom: 20px; box-shadow: 0 2px 6px rgba(0,0,0,0.06); }"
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
            + "</style></head><body><div class='container'>"
            + "<div class='topbar'><h1>Smart Health Lab Analyzer & Score Portal</h1>"
                       + "<div style='display:flex; gap:10px; align-items:center;'>"
            + "<div class='stats'>User: " + escapeHtml(currentUser) + " | My Patients: " + matchCount + "</div>"
            + "<a href='/logout' style='background:#dc3545; color:white; padding:8px 14px; border-radius:20px; text-decoration:none; font-weight:bold; font-size:13px;'>Logout</a>"
            + "</div></div>"
            + apptBanner
            + "<div class='grid'>"
            + "  <div class='box'><h3>1. Register Person</h3>"
            + "    <form action='/addPerson' method='post'>"
            + "      <label>Person ID *</label>"
            + "      <input id='p_id' name='id' placeholder='e.g. P101' required>"
            + "      <label>Full Name *</label>"
            + "      <input id='p_name' name='name' placeholder='Patient Full Name' required>"
            + "      <label>Age *</label>"
            + "      <input id='p_age' name='age' type='number' min='0' max='130' placeholder='Age in years' required>"
            + "      <label>Blood Group *</label>"
            + "      <input id='p_blood' name='blood' placeholder='e.g. O+, B+' required>"
            + "      <button type='submit' class='primary'>Save Person</button>"
            + "    </form></div>"
            + "  <div class='box box-wide'><h3>2. Add Lab Report & Auto Health Score</h3>"
            + "    <div class='scan-zone'>"
            + "      <label style='color:#084298; margin-top:0;'>Upload Full Lab Report PDF / Image (Auto-extracts every test row & reference range)</label>"
            + "      <input type='file' id='r_file' accept='.pdf,.jpg,.jpeg,.png' style='background:white;'>"
            + "      <div id='scan_status' class='scan-status'>Upload PDF/Image to auto-fill test rows & calculate Health Score, or add rows manually below.</div>"
            + "      <div id='raw_box' class='raw-text-box'><label>Extracted PDF Text:</label><textarea id='raw_text' readonly></textarea></div>"
            + "    </div>"
            + "    <form id='reportForm'>"
            + "      <label>Select Person *</label>"
            + "      <select id='r_id' required><option value='' disabled selected>Choose Patient...</option>" + personOptions + "</select>"
            + "      <label>Report / Package Title *</label>"
            + "      <input id='r_test' placeholder='e.g. Comprehensive Health Checkup / CBC' required>"
            + "      <div class='score-card'>"
            + "        <div><b>Calculated Health Score:</b><br><small id='score_desc'>Evaluated automatically from reference ranges</small></div>"
            + "        <div class='score-num' id='score_display'>-- / 100</div>"
            + "      </div>"
            + "      <label>Lab Test Rows (Test Name | Value | Reference Range | Status)</label>"
            + "      <div id='lab_rows_container'></div>"
            + "      <button type='button' id='btn_add_manual' class='btn-add-row'>+ Add Manual Test Row</button>"
            + "      <div style='display:flex; gap:10px;'>"
            + "        <div style='flex:1;'><label>Doctor / Lab Name *</label><input id='r_doctor' placeholder='Dr. Name or Lab' required></div>"
            + "        <div style='flex:1;'><label>Doctor Phone (Optional)</label><input id='r_phone' type='tel' placeholder='+91 9876543210'></div>"
            + "        <div style='flex:1;'><label>Next Appointment (Optional)</label><input id='r_appt' type='date'></div>"
            + "      </div>"
            + "      <button type='submit' id='r_btn' class='primary green'>Save Lab Report & Health Score</button>"
            + "    </form></div>"
            + "</div>"
            + "<form class='search-bar' action='/' method='get'>"
            + "  <input name='q' value='" + escapeHtml(search) + "' placeholder='Search by Patient ID or Name...'>"
            + "  <button type='submit' class='btn-search'>Search</button>"
            + clearBtn
            + "</form>"
            + "<h2>Patient Health Records (" + matchCount + ")</h2>"
            + bodyContent
            + "</div>"
            + "<script>"
            + "if (window.pdfjsLib) { pdfjsLib.GlobalWorkerOptions.workerSrc = 'https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.worker.min.js'; }"
            + "document.getElementById('r_file').addEventListener('change', autoScanFile);"
            + "document.getElementById('reportForm').addEventListener('submit', submitReport);"
            + "document.getElementById('btn_add_manual').addEventListener('click', function() { addLabRow('', '', '', 'Perfect'); });"
            + "addLabRow('', '', '', 'Perfect');"
            + "function evaluateStatus(valStr, refStr) {"
            + "  const vMatch = String(valStr).match(new RegExp('-?[0-9]+(?:\\.[0-9]+)?'));"
            + "  if (!vMatch) return 'Good';"
            + "  const val = parseFloat(vMatch[0]);"
            + "  const rangeMatch = String(refStr).match(new RegExp('([0-9]+(?:\\.[0-9]+)?)\\s*(?:-|to)\\s*([0-9]+(?:\\.[0-9]+)?)', 'i'));"
            + "  if (rangeMatch) {"
            + "    const min = parseFloat(rangeMatch[1]);"
            + "    const max = parseFloat(rangeMatch[2]);"
            + "    if (max > min) {"
            + "      const span = max - min;"
            + "      if (val >= min && val <= max) {"
            + "        const distFromEdge = Math.min(val - min, max - val);"
            + "        return (distFromEdge >= span * 0.15) ? 'Perfect' : 'Good';"
            + "      } else {"
            + "        const deviation = val < min ? (min - val) / span : (val - max) / span;"
            + "        return deviation <= 0.25 ? 'Need Improvement' : 'Bad';"
            + "      }"
            + "    }"
            + "  }"
            + "  const ltMatch = String(refStr).match(new RegExp('(?:<|<=|below|less than|up to|upto)\\s*([0-9]+(?:\\.[0-9]+)?)', 'i'));"
            + "  if (ltMatch) {"
            + "    const max = parseFloat(ltMatch[1]);"
            + "    if (val <= max * 0.8) return 'Perfect';"
            + "    if (val <= max) return 'Good';"
            + "    if (val <= max * 1.25) return 'Need Improvement';"
            + "    return 'Bad';"
            + "  }"
            + "  const gtMatch = String(refStr).match(new RegExp('(?:>|>=|above|greater than)\\s*([0-9]+(?:\\.[0-9]+)?)', 'i'));"
            + "  if (gtMatch) {"
            + "    const min = parseFloat(gtMatch[1]);"
            + "    if (val >= min * 1.2) return 'Perfect';"
            + "    if (val >= min) return 'Good';"
            + "    if (val >= min * 0.8) return 'Need Improvement';"
            + "    return 'Bad';"
            + "  }"
            + "  return 'Good';"
            + "}"
            + "function addLabRow(testName, valStr, refStr, statusOverride) {"
            + "  const container = document.getElementById('lab_rows_container');"
            + "  const div = document.createElement('div');"
            + "  div.className = 'row-inputs';"
            + "  const autoStatus = statusOverride || evaluateStatus(valStr, refStr);"
            + "  const inpName = document.createElement('input');"
            + "  inpName.className = 't-name'; inpName.style.flex = '2'; inpName.placeholder = 'Test Name (e.g. Hemoglobin)'; inpName.value = testName || '';"
            + "  const inpVal = document.createElement('input');"
            + "  inpVal.className = 't-val'; inpVal.style.flex = '1.2'; inpVal.placeholder = 'Value (e.g. 13.5 g/dL)'; inpVal.value = valStr || '';"
            + "  const inpRef = document.createElement('input');"
            + "  inpRef.className = 't-ref'; inpRef.style.flex = '1.3'; inpRef.placeholder = 'Ref Range (e.g. 12.0 - 15.0)'; inpRef.value = refStr || '';"
            + "  const selStat = document.createElement('select');"
            + "  selStat.className = 't-stat'; selStat.style.flex = '1.2';"
            + "  ['Perfect', 'Good', 'Need Improvement', 'Bad'].forEach(function(optVal) {"
            + "    const o = document.createElement('option');"
            + "    o.value = optVal; o.text = optVal;"
            + "    if (optVal === autoStatus) o.selected = true;"
            + "    selStat.appendChild(o);"
            + "  });"
            + "  const btnDel = document.createElement('button');"
            + "  btnDel.type = 'button'; btnDel.innerText = 'X';"
            + "  btnDel.style.cssText = 'background:#dc3545;color:white;border:none;border-radius:4px;padding:6px 9px;cursor:pointer;';"
            + "  inpVal.addEventListener('input', function() { if (inpVal.value && inpRef.value) selStat.value = evaluateStatus(inpVal.value, inpRef.value); recalcScore(); });"
            + "  inpRef.addEventListener('input', function() { if (inpVal.value && inpRef.value) selStat.value = evaluateStatus(inpVal.value, inpRef.value); recalcScore(); });"
            + "  selStat.addEventListener('change', recalcScore);"
            + "  btnDel.addEventListener('click', function() { div.remove(); recalcScore(); });"
            + "  div.appendChild(inpName); div.appendChild(inpVal); div.appendChild(inpRef); div.appendChild(selStat); div.appendChild(btnDel);"
            + "  container.appendChild(div);"
            + "  recalcScore();"
            + "}"
            + "function recalcScore() {"
            + "  const rows = document.querySelectorAll('#lab_rows_container .row-inputs');"
            + "  let totalPts = 0, count = 0;"
            + "  rows.forEach(function(r) {"
            + "    const name = r.querySelector('.t-name').value.trim();"
            + "    const val = r.querySelector('.t-val').value.trim();"
            + "    if (!name && !val) return;"
            + "    const st = r.querySelector('.t-stat').value;"
            + "    count++;"
            + "    if (st === 'Perfect') totalPts += 100;"
            + "    else if (st === 'Good') totalPts += 80;"
            + "    else if (st === 'Need Improvement') totalPts += 50;"
            + "    else totalPts += 20;"
            + "  });"
            + "  const disp = document.getElementById('score_display');"
            + "  const desc = document.getElementById('score_desc');"
            + "  if (count === 0) {"
            + "    disp.innerText = '-- / 100';"
            + "    desc.innerText = 'Add or upload test values to compute score';"
            + "    return 0;"
            + "  }"
            + "  const score = Math.round(totalPts / count);"
            + "  const verdict = score >= 85 ? 'Perfect Health Profile' : score >= 65 ? 'Good Overall' : score >= 45 ? 'Needs Improvement' : 'Needs Medical Attention';"
            + "  disp.innerText = score + ' / 100';"
            + "  disp.style.color = score >= 85 ? '#198754' : score >= 65 ? '#0d6efd' : score >= 45 ? '#fd7e14' : '#dc3545';"
            + "  desc.innerText = verdict + ' (Based on ' + count + ' lab parameters)';"
            + "  return score;"
            + "}"
            + "async function autoScanFile(e) {"
            + "  const file = e.target.files[0];"
            + "  if (!file) return;"
            + "  const status = document.getElementById('scan_status');"
            + "  status.innerText = 'Reading all pages & analyzing lab rows... Please wait.';"
            + "  let fullText = '';"
            + "  let structuredLines = [];"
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
            + "          const str = item.str.trim();"
            + "          if (!str) return;"
            + "          const y = Math.round(item.transform[5] / 6) * 6;"
            + "          if (!lineMap[y]) lineMap[y] = [];"
            + "          lineMap[y].push({ x: item.transform[4], text: str });"
            + "        });"
            + "        const ys = Object.keys(lineMap).map(Number).sort(function(a, b) { return b - a; });"
            + "        structuredLines.push('--- PAGE ' + pNum + ' ---');"
            + "        ys.forEach(function(y) {"
            + "          lineMap[y].sort(function(a, b) { return a.x - b.x; });"
            + "          const rowStr = lineMap[y].map(function(i) { return i.text; }).join(' ');"
            + "          structuredLines.push(rowStr);"
            + "        });"
            + "      }"
            + "      fullText = structuredLines.join(String.fromCharCode(10));"
            + "    } else {"
            + "      if (!window.Tesseract) { throw new Error('OCR engine still loading'); }"
            + "      const res = await Tesseract.recognize(file, 'eng', {"
            + "        logger: function(m) { if (m.status === 'recognizing text') status.innerText = 'Reading image text: ' + Math.round(m.progress * 100) + '%'; }"
            + "      });"
            + "      fullText = res.data.text;"
            + "      structuredLines = fullText.split(String.fromCharCode(10));"
            + "    }"
            + "    document.getElementById('raw_box').style.display = 'block';"
            + "    document.getElementById('raw_text').value = fullText.trim();"
            + "    parseAndFillFields(fullText, structuredLines);"
            + "    status.innerText = 'Done! Every detected lab parameter has been compared with its reference range.';"
            + "  } catch (err) {"
            + "    console.error(err);"
            + "    status.innerText = 'Could not read text automatically (file will still attach). Add rows manually below.';"
            + "  }"
            + "}"
            + "function parseAndFillFields(text, lines) {"
            + "  try {"
            + "    const lowerText = text.toLowerCase();"
            + "    const cleanLines = lines.map(function(l) { return l.trim(); }).filter(function(l) { return l.length > 1 && l.indexOf('--- PAGE') !== 0; });"
            + "    const sel = document.getElementById('r_id');"
            + "    for (let i = 0; i < sel.options.length; i++) {"
            + "      const optText = sel.options[i].text.toLowerCase();"
            + "      const parts = optText.split(' - ');"
            + "      if (parts.length === 2 && parts[1].trim().length > 2 && lowerText.indexOf(parts[1].trim()) !== -1) {"
            + "        sel.selectedIndex = i;"
            + "        break;"
            + "      }"
            + "    }"
            + "    if (lowerText.indexOf('healthians') !== -1) document.getElementById('r_doctor').value = 'Healthians';"
            + "    else if (lowerText.indexOf('lal pathlabs') !== -1) document.getElementById('r_doctor').value = 'Dr. Lal PathLabs';"
            + "    else if (lowerText.indexOf('apollo') !== -1) document.getElementById('r_doctor').value = 'Apollo Diagnostics';"
            + "    else if (lowerText.indexOf('thyrocare') !== -1) document.getElementById('r_doctor').value = 'Thyrocare';"
            + "    else if (lowerText.indexOf('metropolis') !== -1) document.getElementById('r_doctor').value = 'Metropolis';"
            + "    else {"
            + "      const drMatch = text.match(new RegExp('Dr\\.?\\s+[A-Z][a-zA-Z.\\s]{2,30}'));"
            + "      if (drMatch) document.getElementById('r_doctor').value = drMatch[0].trim();"
            + "    }"
            + "    const phoneMatch = text.match(new RegExp('[6-9][0-9]{9}'));"
            + "    if (phoneMatch) document.getElementById('r_phone').value = phoneMatch[0];"
            + "    const knownTests = ['Complete Blood Count', 'CBC', 'Hemogram', 'Blood Sugar Fasting', 'Blood Sugar PP', 'Blood Glucose', 'HbA1c', 'Lipid Profile', 'Liver Function Test', 'LFT', 'Kidney Function Test', 'KFT', 'Thyroid Profile', 'TSH', 'Vitamin D', 'Vitamin B12', 'Iron Studies', 'Ferritin', 'Urine Routine', 'CRP', 'ESR', 'Electrolytes', 'Comprehensive Health Analysis'];"
            + "    let foundTests = [];"
            + "    knownTests.forEach(function(t) {"
            + "      if (lowerText.indexOf(t.toLowerCase()) !== -1 && foundTests.indexOf(t) === -1) foundTests.push(t);"
            + "    });"
            + "    document.getElementById('r_test').value = foundTests.length > 0 ? foundTests.slice(0, 5).join(', ') : 'Diagnostic Lab Report';"
            + "    const container = document.getElementById('lab_rows_container');"
            + "    container.innerHTML = '';"
            + "    let addedCount = 0;"
            + "    let seenTests = {};"
            + "    const skipRx = new RegExp('Booking|Sample|Collection|Page|QR|CREDIBILITY|Helpline|Customer|Age|Female|Male|Address|202[0-9]-[0-9]{2}|Method|Interpretation|Clinical|Note|Verified|Barcode|UHID', 'i');"
            + "    const rangeRx = new RegExp('([0-9]+(?:\\.[0-9]+)?)\\s*(?:-|to)\\s*([0-9]+(?:\\.[0-9]+)?)', 'i');"
            + "    const ineqRx = new RegExp('((?:<|<=|>|>=|below|above|less than|greater than|up to|upto)\\s*[0-9]+(?:\\.[0-9]+)?)', 'i');"
            + "    const unitRx = new RegExp('^(g/dL|mg/dL|ng/mL|pg/mL|uIU/mL|mIU/L|IU/L|U/L|mmol/L|%|/cumm|cells/cumm|thou/uL|mill/uL|fL|pg|mm/hr|mEq/L|gm/dL|gms/dL|lakhs/cumm|mill/cumm)$', 'i');"
            + "    for (let idx = 0; idx < cleanLines.length; idx++) {"
            + "      let compact = cleanLines[idx].replace(new RegExp('\\b([A-Za-z])\\s+(?=[A-Za-z]\\b)', 'g'), '$1');"
            + "      if (skipRx.test(compact)) continue;"
            + "      let combined = compact;"
            + "      if (idx + 1 < cleanLines.length && !rangeRx.test(compact) && !ineqRx.test(compact)) {"
            + "        const nextLine = cleanLines[idx + 1].replace(new RegExp('\\b([A-Za-z])\\s+(?=[A-Za-z]\\b)', 'g'), '$1');"
            + "        if (rangeRx.test(nextLine) || ineqRx.test(nextLine) || new RegExp('^[0-9]').test(nextLine)) {"
            + "          combined = compact + ' ' + nextLine;"
            + "        }"
            + "      }"
            + "      let refStr = '';"
            + "      let beforeRef = combined;"
            + "      const rMatch = combined.match(rangeRx);"
            + "      const iMatch = combined.match(ineqRx);"
            + "      if (rMatch) {"
            + "        refStr = rMatch[1] + ' - ' + rMatch[2];"
            + "        beforeRef = combined.substring(0, rMatch.index).trim();"
            + "      } else if (iMatch) {"
            + "        refStr = iMatch[1].trim();"
            + "        beforeRef = combined.substring(0, iMatch.index).trim();"
            + "      } else {"
            + "        continue;"
            + "      }"
            + "      const valMatches = Array.from(beforeRef.matchAll(new RegExp('([0-9]+(?:\\.[0-9]+)?)', 'g')));"
            + "      if (valMatches.length === 0) continue;"
            + "      const lastVal = valMatches[valMatches.length - 1];"
            + "      const numStr = lastVal[1];"
            + "      let tName = beforeRef.substring(0, lastVal.index).replace(/[:|-]+$/, '').trim();"
            + "      let afterVal = beforeRef.substring(lastVal.index + numStr.length).trim();"
            + "      let unitStr = '';"
            + "      if (afterVal) {"
            + "        const firstTok = afterVal.split(new RegExp('\\s+'))[0];"
            + "        if (unitRx.test(firstTok)) unitStr = firstTok;"
            + "      }"
            + "      if (!unitStr && rMatch) {"
            + "        const afterRef = combined.substring(rMatch.index + rMatch[0].length).trim();"
            + "        const refTok = afterRef.split(new RegExp('\\s+'))[0];"
            + "        if (unitRx.test(refTok)) unitStr = refTok;"
            + "      }"
            + "      tName = tName.replace(new RegExp('\\b(HIGH|LOW|BORDERLINE|NORMAL|ABNORMAL)\\b', 'ig'), '').trim();"
            + "      if (tName.length >= 2 && tName.length <= 55 && !/^(ref|range|method|normal|page|sr|no|test|parameter|result|unit)/i.test(tName)) {"
            + "        const key = tName.toLowerCase();"
            + "        if (!seenTests[key]) {"
            + "          seenTests[key] = true;"
            + "          addLabRow(tName, (numStr + (unitStr ? ' ' + unitStr : '')).trim(), refStr, null);"
            + "          addedCount++;"
            + "        }"
            + "      }"
            + "    }"
            + "    if (addedCount === 0) {"
            + "      addLabRow('', '', '', 'Perfect');"
            + "    }"
            + "  } catch (err) {"
            + "    console.error(err);"
            + "  }"
            + "}"
            + "async function submitReport(e) {"
            + "  e.preventDefault();"
            + "  const btn = document.getElementById('r_btn');"
            + "  btn.disabled = true; btn.innerText = 'Saving...';"
            + "  const rows = document.querySelectorAll('#lab_rows_container .row-inputs');"
            + "  let formattedRows = [];"
            + "  rows.forEach(function(r) {"
            + "    const n = r.querySelector('.t-name').value.trim();"
            + "    const v = r.querySelector('.t-val').value.trim();"
            + "    const ref = r.querySelector('.t-ref').value.trim();"
            + "    const st = r.querySelector('.t-stat').value;"
            + "    if (n || v) {"
            + "      formattedRows.push((n || 'Test') + '::' + (v || '-') + '::' + (ref || '-') + '::' + st);"
            + "    }"
            + "  });"
            + "  const score = recalcScore();"
            + "  const fileInput = document.getElementById('r_file');"
            + "  let fileName = '';"
            + "  let fileData = '';"
            + "  if (fileInput.files.length > 0) {"
            + "    const file = fileInput.files[0];"
            + "    fileName = file.name;"
            + "    fileData = await new Promise(function(resolve) {"
            + "      const reader = new FileReader();"
            + "      reader.onload = function() { resolve(reader.result.split(',')[1]); };"
            + "      reader.readAsDataURL(file);"
            + "    });"
            + "  }"
            + "  const params = new URLSearchParams();"
            + "  params.append('id', document.getElementById('r_id').value);"
            + "  params.append('test', document.getElementById('r_test').value);"
            + "  params.append('result', formattedRows.join(String.fromCharCode(10)));"
            + "  params.append('doctor', document.getElementById('r_doctor').value);"
            + "  params.append('phone', document.getElementById('r_phone').value);"
            + "  params.append('appt', document.getElementById('r_appt').value);"
            + "  params.append('score', String(score));"
            + "  params.append('fileName', fileName);"
            + "  params.append('fileData', fileData);"
            + "  await fetch('/addReport', { method: 'POST', body: params });"
            + "  window.location.href = '/';"
            + "}"
            + "</script></body></html>";

        sendHtml(exchange, html);
    }

        private static void handlePrintReport(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null) { exchange.getResponseHeaders().set("Location", "/login"); exchange.sendResponseHeaders(302, -1); return; }
        Map<String, String> queryParams = parseQuery(exchange.getRequestURI().getRawQuery());
        String id = queryParams.get("id");
        Person p = database.get(currentUser + "::" + id);

        if (p == null) {
            sendHtml(exchange, "<h3>Patient not found or access denied.</h3>");
            return;
        }

        StringBuilder content = new StringBuilder();
        if (p.reports.isEmpty()) {
            content.append("<p style='color:gray;'>No diagnostic reports recorded.</p>");
        } else {
            for (HealthReport r : p.reports) {
                String docInfo = escapeHtml(r.doctor) + (r.doctorPhone.isEmpty() ? "" : " (Ph: " + escapeHtml(r.doctorPhone) + ")");
                String apptInfo = r.nextAppointment.isEmpty() ? "" : " | <b>Next Appt:</b> " + escapeHtml(r.nextAppointment);
                content.append("<div style='margin-bottom:22px; border:1px solid #ccc; padding:12px; border-radius:6px;'>")
                       .append("<div style='margin-bottom:8px; font-size:14px;'><b>").append(escapeHtml(r.testName))
                       .append("</b> &mdash; Date: ").append(escapeHtml(r.date))
                       .append(" | Dr/Lab: ").append(docInfo).append(apptInfo).append("</div>")
                       .append(renderLabTable(r.result, r.healthScore))
                       .append("</div>");
            }
        }

        String printHtml = "<!DOCTYPE html><html><head><title>Medical Report - " + escapeHtml(p.name) + "</title>"
            + "<style>"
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
            + "</style></head><body>"
            + "<button class='print-btn' onclick='window.print()'>Print or Save as PDF</button>"
            + "<div class='header'><div><h1>CLINICAL HEALTH &amp; LAB ANALYSIS</h1><div>Private Patient Diagnostic Summary</div></div>"
            + "<div><b>Generated:</b> " + LocalDate.now() + "</div></div>"
            + "<div class='patient-box'>"
            + "  <div><b>Patient Name:</b> " + escapeHtml(p.name) + "<br><b>Patient ID:</b> " + escapeHtml(p.id) + "</div>"
            + "  <div><b>Age:</b> " + p.age + " Years<br><b>Blood Group:</b> " + escapeHtml(p.bloodGroup) + "</div>"
            + "</div>"
            + content
            + "<div class='footer'><span>Account: " + escapeHtml(currentUser) + "</span><span>Authorized Signature: ______________________</span></div>"
            + "</body></html>";

        sendHtml(exchange, printHtml);
    }

    private static void handleAddPerson(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null) { exchange.getResponseHeaders().set("Location", "/login"); exchange.sendResponseHeaders(302, -1); return; }
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, String> params = parseForm(exchange);
            String id = params.get("id").trim();
            String name = params.get("name").trim();
            int age = Integer.parseInt(params.get("age").trim());
            String blood = params.get("blood").trim();
            database.put(currentUser + "::" + id, new Person(id, name, age, blood, currentUser));
            if (dbConn != null) {
                try (PreparedStatement ps = dbConn.prepareStatement("INSERT INTO persons (id, owner_id, name, age, blood_group) VALUES (?, ?, ?, ?, ?) ON CONFLICT (owner_id, id) DO UPDATE SET name=EXCLUDED.name, age=EXCLUDED.age, blood_group=EXCLUDED.blood_group")) {
                    ps.setString(1, id); ps.setString(2, currentUser); ps.setString(3, name); ps.setInt(4, age); ps.setString(5, blood);
                    ps.executeUpdate();
                } catch (SQLException e) { e.printStackTrace(); }
            } else { saveToFile(); }
        }
        redirectHome(exchange);
    }

    private static void handleAddReport(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null) { exchange.sendResponseHeaders(401, -1); return; }
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, String> params = parseForm(exchange);
            Person p = database.get(currentUser + "::" + params.get("id"));
            if (p != null) {
                String savedFileName = "";
                String origName = params.getOrDefault("fileName", "").trim();
                String base64Data = params.getOrDefault("fileData", "").trim();
                if (!origName.isEmpty() && !base64Data.isEmpty()) {
                    String safeName = System.currentTimeMillis() + "_" + origName.replaceAll("[^a-zA-Z0-9._-]", "_");
                    Files.write(Paths.get(UPLOAD_DIR, safeName), Base64.getDecoder().decode(base64Data));
                    savedFileName = safeName;
                }
                int score = 0;
                try { score = Integer.parseInt(params.getOrDefault("score", "0").trim()); } catch (Exception ignored) {}
                HealthReport rep = new HealthReport(
                    params.getOrDefault("test", "").trim(), params.getOrDefault("result", "").trim(),
                    params.getOrDefault("doctor", "").trim(), params.getOrDefault("phone", "").trim(),
                    params.getOrDefault("appt", "").trim(), savedFileName, score
                );
                p.reports.add(rep);
                if (dbConn != null) {
                    try (PreparedStatement ps = dbConn.prepareStatement("INSERT INTO reports (owner_id, person_id, r_date, test_name, result, doctor, doctor_phone, next_appt, file_name, file_data, health_score) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                        ps.setString(1, currentUser); ps.setString(2, p.id); ps.setString(3, rep.date); ps.setString(4, rep.testName);
                        ps.setString(5, rep.result); ps.setString(6, rep.doctor); ps.setString(7, rep.doctorPhone);
                        ps.setString(8, rep.nextAppointment); ps.setString(9, savedFileName);
                        ps.setString(10, base64Data); ps.setInt(11, score);
                        ps.executeUpdate();
                    } catch (SQLException e) { e.printStackTrace(); }
                } else { saveToFile(); }
            }
        }
        sendHtml(exchange, "OK");
    }

    private static void handleServeFile(HttpExchange exchange) throws IOException {
        if (getLoggedInUser(exchange) == null) { exchange.sendResponseHeaders(401, -1); return; }
        String path = exchange.getRequestURI().getPath();
        String fileName = path.replaceFirst("^/uploads/", "");
        if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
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
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null) { exchange.getResponseHeaders().set("Location", "/login"); exchange.sendResponseHeaders(302, -1); return; }
        if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            Map<String, String> params = parseForm(exchange);
            String id = params.get("id");
            Person removed = database.remove(currentUser + "::" + id);
            if (removed != null) {
                for (HealthReport r : removed.reports) {
                    if (!r.fileName.isEmpty()) new File(UPLOAD_DIR, r.fileName).delete();
                }
            }
            if (dbConn != null) {
                try (PreparedStatement ps = dbConn.prepareStatement("DELETE FROM persons WHERE owner_id = ? AND id = ?")) {
                    ps.setString(1, currentUser); ps.setString(2, id); ps.executeUpdate();} catch (SQLException e) { e.printStackTrace(); }
try (PreparedStatement ps = dbConn.prepareStatement("DELETE FROM reports WHERE owner_id = ? AND person_id = ?")) {
ps.setString(1, currentUser); ps.setString(2, id); ps.executeUpdate();
} catch (SQLException e) { e.printStackTrace(); }
} else { saveToFile(); }
}
redirectHome(exchange);
}
private static void handleDeleteReport(HttpExchange exchange) throws IOException {
String currentUser = getLoggedInUser(exchange);
if (currentUser == null) { exchange.getResponseHeaders().set("Location", "/login"); exchange.sendResponseHeaders(302, -1); return; }
if ("POST".equalsIgnoreCase(exchange.getRequestMethod())) {
Map<String, String> params = parseForm(exchange);
Person p = database.get(currentUser + "::" + params.get("id"));
int index = Integer.parseInt(params.get("index"));
if (p != null && index >= 0 && index < p.reports.size()) {
HealthReport r = p.reports.remove(index);
if (!r.fileName.isEmpty()) new File(UPLOAD_DIR, r.fileName).delete();
if (dbConn != null) {
try (PreparedStatement ps = dbConn.prepareStatement("DELETE FROM reports WHERE owner_id = ? AND person_id = ? AND test_name = ? AND r_date = ?")) {
ps.setString(1, currentUser); ps.setString(2, p.id); ps.setString(3, r.testName); ps.setString(4, r.date);
ps.executeUpdate();
} catch (SQLException e) { e.printStackTrace(); }
} else { saveToFile(); }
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
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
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
                    out.println("REPORT2|" + sanitize(p.id) + "|" + sanitize(r.date) + "|" + sanitize(r.testName)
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
                String[] parts = line.split("\\|", -1);
                if (parts.length >= 5 && parts[0].equals("PERSON")) {
                                database.put("admin::" + parts[1], new Person(parts[1], parts[2], Integer.parseInt(parts[3]), parts[4], "admin"));
                } else if (parts.length >= 6 && parts[0].equals("REPORT") && database.containsKey(parts[1])) {
                    String phone = parts.length > 6 ? parts[6] : "";
                    String appt = parts.length > 7 ? parts[7] : "";
                    String fName = parts.length > 8 ? parts[8] : "";
                    HealthReport r = new HealthReport(parts[3], parts[4], parts[5], phone, appt, fName, 0);
                    r.date = parts[2];
                    database.get(parts[1]).reports.add(r);
                } else if (parts.length >= 10 && parts[0].equals("REPORT2") && database.containsKey(parts[1])) {
                    String decodedRes = new String(Base64.getDecoder().decode(parts[4]), StandardCharsets.UTF_8);
                    int sc = 0;
                    try { sc = Integer.parseInt(parts[9]); } catch (Exception ignored) {}
                    HealthReport r = new HealthReport(parts[3], decodedRes, parts[5], parts[6], parts[7], parts[8], sc);
                    r.date = parts[2];
                    database.get(parts[1]).reports.add(r);
                }
            }
        } catch (IOException ignored) {}
    }
}
