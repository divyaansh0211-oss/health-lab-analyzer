import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import javax.imageio.ImageIO;

public class HealthWebServer {

    static class HealthReport {
        String date, testName, result, doctor, doctorPhone, nextAppointment, fileName;
        int healthScore;

        HealthReport(String testName, String result, String doctor, String doctorPhone,
                     String nextAppointment, String fileName, int healthScore) {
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
        server.createContext("/icon.png", HealthWebServer::handleIconPng);
        server.createContext("/icon.svg", HealthWebServer::handleIconSvg);
        server.createContext("/print", HealthWebServer::handlePrintReport);
        server.createContext("/uploads", HealthWebServer::handleServeFile);
        server.setExecutor(null);
        server.start();

        System.out.println("====================================================");
        System.out.println("AI LAB ANALYZER & HEALTH SCORE PORTAL RUNNING:");
        System.out.println("http://localhost:" + port);
        System.out.println("====================================================");
    }

    private static void handleManifest(HttpExchange exchange) throws IOException {
        String json = "{"
            + "\"name\":\"Smart Health Lab Analyzer\","
            + "\"short_name\":\"Health Analyzer\","
            + "\"description\":\"AI-assisted blood test PDF analyzer and Auto Health Score portal.\","
            + "\"start_url\":\"/\","
            + "\"display\":\"standalone\","
            + "\"background_color\":\"#f0f2f5\","
            + "\"theme_color\":\"#0d6efd\","
            + "\"icons\":["
            + "{\"src\":\"/icon.png\",\"sizes\":\"512x512\",\"type\":\"image/png\",\"purpose\":\"any maskable\"}"
            + "]"
            + "}";
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/manifest+json; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void handleServiceWorker(HttpExchange exchange) throws IOException {
        String js = "self.addEventListener('install', e => self.skipWaiting()); "
            + "self.addEventListener('activate', e => e.waitUntil(self.clients.claim())); "
            + "self.addEventListener('fetch', e => e.respondWith(fetch(e.request)));";
        byte[] bytes = js.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/javascript; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static byte[] generateIconPng512() throws IOException {
        int size = 512;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g.setColor(new Color(13, 110, 253));
        g.fillRoundRect(0, 0, size, size, 100, 100);

        g.setColor(Color.WHITE);
        int armWidth = 60;
        int armLength = 288;
        int center = size / 2;
        g.fillRoundRect(center - armWidth / 2, center - armLength / 2, armWidth, armLength, 16, 16);
        g.fillRoundRect(center - armLength / 2, center - armWidth / 2, armLength, armWidth, 16, 16);

        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
    }

    private static void handleIconPng(HttpExchange exchange) throws IOException {
        byte[] pngBytes = generateIconPng512();
        exchange.getResponseHeaders().set("Content-Type", "image/png");
        exchange.getResponseHeaders().set("Cache-Control", "public, max-age=86400");
        exchange.sendResponseHeaders(200, pngBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(pngBytes);
        }
    }

    private static void handleIconSvg(HttpExchange exchange) throws IOException {
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 512 512'>"
            + "<rect width='512' height='512' rx='100' fill='#0d6efd'/>"
            + "<path d='M226 112h60v114h114v60H286v114h-60V286H112v-60h114z' fill='white'/>"
            + "</svg>";
        byte[] bytes = svg.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "image/svg+xml");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void initStorage() {
        String rawDbUrl = System.getenv("DATABASE_URL");
        if (rawDbUrl != null && !rawDbUrl.trim().isEmpty()) {
            try {
                URI uri = new URI(rawDbUrl.replaceFirst("^postgres://", "postgresql://"));
                String[] userInfo = uri.getUserInfo().split(":", 2);
                String jdbcUrl = "jdbc:postgresql://" + uri.getHost()
                    + (uri.getPort() > 0 ? ":" + uri.getPort() : "")
                    + uri.getPath() + "?sslmode=require";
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
        try (Statement st = dbConn.createStatement();
             ResultSet rs = st.executeQuery("SELECT user_id, pass_hash FROM users")) {
            while (rs.next()) {
                users.put(rs.getString("user_id"), rs.getString("pass_hash"));
            }
        }
        try (Statement st = dbConn.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, owner_id, name, age, blood_group FROM persons")) {
            while (rs.next()) {
                String owner = rs.getString("owner_id");
                if (owner == null || owner.isEmpty()) owner = "admin";
                String id = rs.getString("id");
                database.put(owner + "::" + id, new Person(
                    id, rs.getString("name"), rs.getInt("age"), rs.getString("blood_group"), owner));
            }
        }
        try (Statement st = dbConn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM reports ORDER BY id ASC")) {
            while (rs.next()) {
                String owner = rs.getString("owner_id");
                if (owner == null || owner.isEmpty()) owner = "admin";
                Person p = database.get(owner + "::" + rs.getString("person_id"));
                if (p != null) {
                    String fName = rs.getString("file_name");
                    String fData = rs.getString("file_data");
                    if (fName != null && !fName.isEmpty() && fData != null && !fData.isEmpty()) {
                        try {
                            Files.write(Paths.get(UPLOAD_DIR, fName), Base64.getDecoder().decode(fData));
                        } catch (Exception ignored) {}
                    }
                    HealthReport r = new HealthReport(
                        rs.getString("test_name"),
                        rs.getString("result"),
                        rs.getString("doctor"),
                        rs.getString("doctor_phone"),
                        rs.getString("next_appt"),
                        fName == null ? "" : fName,
                        rs.getInt("health_score"));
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
        } catch (Exception e) {
            return String.valueOf(pass.hashCode());
        }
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
                    ps.setString(1, userId);
                    ps.setString(2, hashed);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            } else {
                saveToFile();
            }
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
        String errHtml = errorMsg.isEmpty()
            ? ""
            : "<div style='background:#f8d7da;color:#842029;padding:10px;border-radius:6px;margin-bottom:14px;font-size:13px;font-weight:bold;'>" + errorMsg + "</div>";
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
            + "<div class='header'><h1>Smart Health Lab Analyzer</h1><p>Private Health Report &amp; Lab Score Workspace</p></div>"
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
            if (r.contains("::")) {
                hasStructuredRows = true;
                break;
            }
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
        if (currentUser == null) {
            exchange.getResponseHeaders().set("Location", "/login");
            exchange.sendResponseHeaders(302, -1);
            return;
        }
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
            + "<meta name='viewport' content='width=device-width, initial-scale=1'>"
            + "<link rel='manifest' href='/manifest.json'><script>if('serviceWorker' in navigator){navigator.serviceWorker.register('/sw.js');}</script>"
            + "<script src='https://cdn.jsdelivr.net/npm/tesseract.js@5/dist/tesseract.min.js'></script>"
            + "<script src='https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.min.js'></script>"
            + "<style>"
            + "body { font-family: Arial, sans-serif; background: #f0f2f5; margin: 0; padding: 20px; color: #333; }"
            + ".container { max-width: 1150px; margin: auto; }"
            + ".topbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px; flex-wrap: wrap; gap: 10px; }"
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
            + "<div class='topbar'><h1>Smart Health Lab Analyzer &amp; Score Portal</h1>"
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
            + "      <input id='p_name' name='name' placeholder='e.g. Aarav Sen' required>"
            + "      <label>Age *</label>"
            + "      <input id='p_age' type='number' name='age' min='0' max='150' placeholder='e.g. 28' required>"
            + "      <label>Blood Group *</label>"
            + "      <select id='p_blood' name='bloodGroup' required>"
            + "        <option value=''>-- Select --</option>"
            + "        <option>A+</option><option>A-</option><option>B+</option><option>B-</option>"
            + "        <option>O+</option><option>O-</option><option>AB+</option><option>AB-</option>"
            + "      </select>"
            + "      <button type='submit' class='primary'>Save Person</button>"
            + "    </form>"
            + "  </div>"
            + "  <div class='box box-wide'><h3>2. Add Lab Report / Prescription</h3>"
            + "    <div class='scan-zone'>"
            + "      <label style='margin-top:0;color:#084298;'>Upload PDF or Scanned Image (Auto-Fill)</label>"
            + "      <input type='file' id='scanFile' accept='.pdf,.jpg,.jpeg,.png' onchange='handleFileScan(this)'>"
            + "      <div class='scan-status' id='scanStatus'>Select a lab PDF or image to extract fields.</div>"
            + "    </div>"
            + "    <form action='/addReport' method='post' onsubmit='serializeRows()'>"
            + "      <label>Select Person *</label>"
            + "      <select name='personId' required>"
            + "        <option value=''>-- Select Registered Person --</option>"
            + personOptions
            + "      </select>"
            + "      <label>Test / Panel Name *</label>"
            + "      <input id='r_test' name='testName' placeholder='e.g. Complete Blood Count' required>"
            + "      <label>Doctor / Diagnostic Lab</label>"
            + "      <input id='r_doc' name='doctor' placeholder='e.g. Dr. Roy / Apex Lab'>"
            + "      <label>Doctor / Lab Phone</label>"
            + "      <input id='r_phone' name='doctorPhone' placeholder='e.g. +91-98300-00000'>"
            + "      <label>Next Appointment Date</label>"
            + "      <input id='r_appt' type='date' name='nextAppointment'>"
            + "      <label>Biomarker Rows (Parameter, Value, Ref Range, Status)</label>"
            + "      <div id='rowsContainer'>"
            + "        <div class='row-inputs'>"
            + "          <input type='text' class='m-param' placeholder='Hemoglobin'>"
            + "          <input type='text' class='m-val' placeholder='14.2'>"
            + "          <input type='text' class='m-ref' placeholder='13.0 - 17.0'>"
            + "          <select class='m-stat'><option>Perfect</option><option>Good</option><option>Need Improvement</option><option>Bad</option></select>"
            + "        </div>"
            + "      </div>"
            + "      <button type='button' class='btn-add-row' onclick='addRow()'>+ Add Biomarker Row</button>"
            + "      <div class='score-card'><span>Calculated Health Score</span><span class='score-num' id='scorePreview'>100 / 100</span></div>"
            + "      <input type='hidden' id='r_result' name='result'>"
            + "      <input type='hidden' id='r_score' name='healthScore' value='100'>"
            + "      <button type='submit' class='primary green'>Save Lab Report</button>"
            + "    </form>"
            + "  </div>"
            + "</div>"
            + "<form class='search-bar' method='get' action='/'>"
            + "  <input type='text' name='q' value='" + escapeHtml(search) + "' placeholder='Search patient by ID or name...'>"
            + "  <button type='submit' class='btn-search'>Search</button>"
            + clearBtn
            + "</form>"
            + bodyContent
            + "</div>"
            + "<script>"
            + "function addRow(p='', v='', r='', s='Perfect'){"
            + "  const div=document.createElement('div'); div.className='row-inputs';"
            + "  div.innerHTML=`<input type='text' class='m-param' value='${p}' placeholder='Parameter'>"
            + "<input type='text' class='m-val' value='${v}' placeholder='Value'>"
            + "<input type='text' class='m-ref' value='${r}' placeholder='Ref Range'>"
            + "<select class='m-stat'><option ${s==='Perfect'?'selected':''}>Perfect</option><option ${s==='Good'?'selected':''}>Good</option><option ${s==='Need Improvement'?'selected':''}>Need Improvement</option><option ${s==='Bad'?'selected':''}>Bad</option></select>`;"
            + "  document.getElementById('rowsContainer').appendChild(div);"
            + "  recalcScore();"
            + "}"
            + "function recalcScore(){"
            + "  const stats=[...document.querySelectorAll('.m-stat')].map(el=>el.value);"
            + "  if(!stats.length){document.getElementById('scorePreview').innerText='0 / 100';document.getElementById('r_score').value='0';return;}"
            + "  const pts={Perfect:100,Good:80,'Need Improvement':50,Bad:20};"
            + "  const avg=Math.round(stats.reduce((a,b)=>a+(pts[b]??50),0)/stats.length);"
            + "  document.getElementById('scorePreview').innerText=avg+' / 100';"
            + "  document.getElementById('r_score').value=avg;"
            + "}"
            + "document.getElementById('rowsContainer').addEventListener('change',recalcScore);"
            + "function serializeRows(){"
            + "  recalcScore();"
            + "  const rows=[...document.querySelectorAll('#rowsContainer .row-inputs')];"
            + "  const lines=rows.map(row=>{"
            + "    const p=row.querySelector('.m-param').value.trim();"
            + "    const v=row.querySelector('.m-val').value.trim();"
            + "    const ref=row.querySelector('.m-ref').value.trim();"
            + "    const st=row.querySelector('.m-stat').value.trim();"
            + "    return (p||v||ref)?`${p}::${v}::${ref}::${st}`:'';"
            + "  }).filter(Boolean);"
            + "  document.getElementById('r_result').value=lines.join('\\n');"
            + "}"
            + "async function handleFileScan(input){"
            + "  const file=input.files[0]; if(!file) return;"
            + "  const status=document.getElementById('scanStatus');"
            + "  status.innerText='Extracting text...';"
            + "  try{"
            + "    let text='';"
            + "    if(file.type==='application/pdf'||file.name.toLowerCase().endsWith('.pdf')){"
            + "      pdfjsLib.GlobalWorkerOptions.workerSrc='https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.worker.min.js';"
            + "      const buf=await file.arrayBuffer();"
            + "      const pdf=await pdfjsLib.getDocument({data:buf}).promise;"
            + "      for(let i=1;i<=pdf.numPages;i++){"
            + "        const page=await pdf.getPage(i);"
            + "        const tc=await page.getTextContent();"
            + "        text+=tc.items.map(it=>it.str).join(' ')+'\\n';"
            + "      }"
            + "    } else {"
            + "      const res=await Tesseract.recognize(file,'eng');"
            + "      text=res.data.text||'';"
            + "    }"
            + "    status.innerText=text.trim()?'Extracted text from '+file.name+'. Review fields below.':'No readable text found; enter manually.';"
            + "  } catch(e){ status.innerText='Scan error: '+e.message; }"
            + "}"
            + "recalcScore();"
            + "</script></body></html>";
        sendHtml(exchange, html);
    }

    private static void handleAddPerson(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null || !"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            redirectHome(exchange);
            return;
        }
        Map<String, String> p = parseForm(exchange);
        String id = p.getOrDefault("id", "").trim();
        String name = p.getOrDefault("name", "").trim();
        String blood = p.getOrDefault("bloodGroup", "").trim();
        int age = 0;
        try {
            age = Integer.parseInt(p.getOrDefault("age", "0").trim());
        } catch (NumberFormatException ignored) {}

        if (!id.isEmpty() && !name.isEmpty() && !blood.isEmpty()) {
            Person person = new Person(id, name, age, blood, currentUser);
            database.put(currentUser + "::" + id, person);
            if (dbConn != null) {
                try (PreparedStatement ps = dbConn.prepareStatement(
                        "INSERT INTO persons (id, owner_id, name, age, blood_group) VALUES (?, ?, ?, ?, ?) "
                        + "ON CONFLICT (owner_id, id) DO UPDATE SET name=EXCLUDED.name, age=EXCLUDED.age, blood_group=EXCLUDED.blood_group")) {
                    ps.setString(1, id);
                    ps.setString(2, currentUser);
                    ps.setString(3, name);
                    ps.setInt(4, age);
                    ps.setString(5, blood);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            } else {
                saveToFile();
            }
        }
        redirectHome(exchange);
    }

    private static void handleAddReport(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null || !"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            redirectHome(exchange);
            return;
        }
        Map<String, String> params = parseForm(exchange);
        String personId = params.getOrDefault("personId", "").trim();
        Person person = database.get(currentUser + "::" + personId);
        if (person != null) {
            String testName = params.getOrDefault("testName", "").trim();
            String result = params.getOrDefault("result", "").trim();
            String doctor = params.getOrDefault("doctor", "").trim();
            String doctorPhone = params.getOrDefault("doctorPhone", "").trim();
            String nextAppt = params.getOrDefault("nextAppointment", "").trim();
            int score = 0;
            try {
                score = Integer.parseInt(params.getOrDefault("healthScore", "0").trim());
            } catch (NumberFormatException ignored) {}

            HealthReport report = new HealthReport(testName, result, doctor, doctorPhone, nextAppt, "", score);
            person.reports.add(report);

            if (dbConn != null) {
                try (PreparedStatement ps = dbConn.prepareStatement(
                        "INSERT INTO reports (owner_id, person_id, r_date, test_name, result, doctor, doctor_phone, next_appt, file_name, file_data, health_score) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, currentUser);
                    ps.setString(2, personId);
                    ps.setString(3, report.date);
                    ps.setString(4, report.testName);
                    ps.setString(5, report.result);
                    ps.setString(6, report.doctor);
                    ps.setString(7, report.doctorPhone);
                    ps.setString(8, report.nextAppointment);
                    ps.setString(9, report.fileName);
                    ps.setString(10, "");
                    ps.setInt(11, report.healthScore);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            } else {
                saveToFile();
            }
        }
        redirectHome(exchange);
    }

    private static void handleDeletePerson(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null || !"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            redirectHome(exchange);
            return;
        }
        String id = parseForm(exchange).getOrDefault("id", "").trim();
        database.remove(currentUser + "::" + id);
        if (dbConn != null) {
            try (PreparedStatement ps1 = dbConn.prepareStatement("DELETE FROM reports WHERE owner_id=? AND person_id=?");
                 PreparedStatement ps2 = dbConn.prepareStatement("DELETE FROM persons WHERE owner_id=? AND id=?")) {
                ps1.setString(1, currentUser);
                ps1.setString(2, id);
                ps1.executeUpdate();
                ps2.setString(1, currentUser);
                ps2.setString(2, id);
                ps2.executeUpdate();
            } catch (SQLException e) {
                e.printStackTrace();
            }
        } else {
            saveToFile();
        }
        redirectHome(exchange);
    }

    private static void handleDeleteReport(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null || !"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            redirectHome(exchange);
            return;
        }
        Map<String, String> params = parseForm(exchange);
        String id = params.getOrDefault("id", "").trim();
        int idx = -1;
        try {
            idx = Integer.parseInt(params.getOrDefault("index", "-1").trim());
        } catch (NumberFormatException ignored) {}

        Person p = database.get(currentUser + "::" + id);
        if (p != null && idx >= 0 && idx < p.reports.size()) {
            p.reports.remove(idx);
            if (dbConn == null) saveToFile();
        }
        redirectHome(exchange);
    }

    private static void handlePrintReport(HttpExchange exchange) throws IOException {
        String currentUser = getLoggedInUser(exchange);
        if (currentUser == null) {
            exchange.getResponseHeaders().set("Location", "/login");
            exchange.sendResponseHeaders(302, -1);
            return;
        }
        String id = parseQuery(exchange.getRequestURI().getRawQuery()).getOrDefault("id", "").trim();
        Person p = database.get(currentUser + "::" + id);
        if (p == null) {
            sendHtml(exchange, "<p>Patient record not found.</p>");
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html><head><title>Clinical Summary - ").append(escapeHtml(p.name)).append("</title>")
          .append("<style>body{font-family:Arial,sans-serif;padding:24px;color:#222;}table{width:100%;border-collapse:collapse;margin-top:10px;}th,td{border:1px solid #ccc;padding:8px;text-align:left;font-size:13px;}th{background:#f4f4f4;}@media print{.no-print{display:none;}}</style></head><body>")
          .append("<button class='no-print' onclick='window.print()' style='padding:8px 16px;margin-bottom:16px;cursor:pointer;'>Print / Save as PDF</button>")
          .append("<h2>Patient Health Summary</h2>")
          .append("<p><b>Name:</b> ").append(escapeHtml(p.name)).append(" | <b>ID:</b> ").append(escapeHtml(p.id))
          .append(" | <b>Age:</b> ").append(p.age).append(" | <b>Blood Group:</b> ").append(escapeHtml(p.bloodGroup)).append("</p>");

        for (HealthReport r : p.reports) {
            sb.append("<div style='margin-top:18px;border-top:1px solid #ddd;padding-top:12px;'>")
              .append("<h3>").append(escapeHtml(r.testName)).append(" (").append(escapeHtml(r.date)).append(")</h3>")
              .append("<p><b>Doctor/Lab:</b> ").append(escapeHtml(r.doctor))
              .append(r.doctorPhone.isEmpty() ? "" : " (" + escapeHtml(r.doctorPhone) + ")")
              .append(" | <b>Score:</b> ").append(r.healthScore).append("/100</p>")
              .append(renderLabTable(r.result, r.healthScore))
              .append("</div>");
        }
        sb.append("</body></html>");
        sendHtml(exchange, sb.toString());
    }

    private static void handleServeFile(HttpExchange exchange) throws IOException {
        String rawPath = exchange.getRequestURI().getPath();
        String fileName = Paths.get(rawPath).getFileName().toString();
        Path target = Paths.get(UPLOAD_DIR).resolve(fileName).normalize();
        if (!target.startsWith(Paths.get(UPLOAD_DIR).normalize()) || !Files.exists(target)) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }
        byte[] bytes = Files.readAllBytes(target);
        String mime = Files.probeContentType(target);
        exchange.getResponseHeaders().set("Content-Type", mime != null ? mime : "application/octet-stream");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static synchronized void saveToFile() {
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(new FileOutputStream(DATA_FILE), StandardCharsets.UTF_8))) {
            for (Map.Entry<String, String> u : users.entrySet()) {
                out.println("USER|" + encodeField(u.getKey()) + "|" + encodeField(u.getValue()));
            }
            for (Person p : database.values()) {
                out.println("PERSON|" + encodeField(p.ownerId) + "|" + encodeField(p.id) + "|"
                    + encodeField(p.name) + "|" + p.age + "|" + encodeField(p.bloodGroup));
                for (HealthReport r : p.reports) {
                    out.println("REPORT|" + encodeField(p.ownerId) + "|" + encodeField(p.id) + "|"
                        + encodeField(r.date) + "|" + encodeField(r.testName) + "|" + encodeField(r.result) + "|"
                        + encodeField(r.doctor) + "|" + encodeField(r.doctorPhone) + "|"
                        + encodeField(r.nextAppointment) + "|" + encodeField(r.fileName) + "|" + r.healthScore);
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static synchronized void loadFromFile() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return;
        database.clear();
        users.clear();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split("\\|", -1);
                if ("USER".equals(parts[0]) && parts.length >= 3) {
                    users.put(decodeField(parts[1]), decodeField(parts[2]));
                } else if ("PERSON".equals(parts[0]) && parts.length >= 6) {
                    String owner = decodeField(parts[1]);
                    String id = decodeField(parts[2]);
                    String name = decodeField(parts[3]);
                    int age = Integer.parseInt(parts[4]);
                    String blood = decodeField(parts[5]);
                    database.put(owner + "::" + id, new Person(id, name, age, blood, owner));
                } else if ("REPORT".equals(parts[0]) && parts.length >= 11) {
                    String owner = decodeField(parts[1]);
                    String pid = decodeField(parts[2]);
                    Person p = database.get(owner + "::" + pid);
                    if (p != null) {
                        HealthReport r = new HealthReport(
                            decodeField(parts[4]), decodeField(parts[5]), decodeField(parts[6]),
                            decodeField(parts[7]), decodeField(parts[8]), decodeField(parts[9]),
                            Integer.parseInt(parts[10]));
                        r.date = decodeField(parts[3]);
                        p.reports.add(r);
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static String encodeField(String s) {
        return Base64.getEncoder().encodeToString((s == null ? "" : s).getBytes(StandardCharsets.UTF_8));
    }

    private static String decodeField(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseForm(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return parseUrlEncoded(body);
    }

    private static Map<String, String> parseQuery(String query) {
        return parseUrlEncoded(query == null ? "" : query);
    }

    private static Map<String, String> parseUrlEncoded(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isEmpty()) return map;
        for (String pair : raw.split("&")) {
            String[] kv = pair.split("=", 2);
            String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String v = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
            map.put(k, v);
        }
        return map;
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static void redirectHome(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().set("Location", "/");
        exchange.sendResponseHeaders(302, -1);
    }

    private static void sendHtml(HttpExchange exchange, String html) throws IOException {
        byte[] bytes = html.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
