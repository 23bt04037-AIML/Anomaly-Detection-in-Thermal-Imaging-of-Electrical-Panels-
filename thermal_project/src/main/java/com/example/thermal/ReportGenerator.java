package com.example.thermal;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class ReportGenerator {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Generates a full HTML report from a list of detection results.
     */
    public static void generateHTMLReport(List<Result> results, File outputFile) throws IOException {
        long critical = results.stream().filter(r -> "CRITICAL".equalsIgnoreCase(r.getSeverity())).count();
        long warning  = results.stream().filter(r -> "WARNING".equalsIgnoreCase(r.getSeverity())).count();
        long normal   = results.stream().filter(r -> "NORMAL".equalsIgnoreCase(r.getSeverity())).count();

        Map<String, Long> faultTypes = results.stream()
                .filter(r -> !"None".equals(r.getPrimaryFaultType()))
                .collect(Collectors.groupingBy(Result::getPrimaryFaultType, Collectors.counting()));

        String reportTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMMM dd, yyyy  HH:mm"));
        String user = Main.getCurrentUser() != null ? Main.getCurrentUser().getUsername() : "Unknown";

        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang='en'><head>\n");
        sb.append("<meta charset='UTF-8'>\n");
        sb.append("<title>Thermal Detection Report</title>\n");
        sb.append("<style>\n");
        sb.append("body{font-family:'Consolas',monospace;background:#0d1117;color:#e6edf3;margin:0;padding:24px;}\n");
        sb.append(".header{background:#161b22;border-bottom:2px solid #30363d;padding:20px 28px;margin-bottom:24px;}\n");
        sb.append(".title{font-size:24px;color:#00fff5;font-weight:bold;margin:0;}\n");
        sb.append(".subtitle{font-size:11px;color:#ff6b35;letter-spacing:2px;margin:6px 0 0;}\n");
        sb.append(".meta{color:#8b949e;font-size:12px;margin-top:8px;}\n");
        sb.append(".cards{display:flex;gap:16px;margin-bottom:24px;flex-wrap:wrap;}\n");
        sb.append(".card{background:#161b22;border:1px solid #30363d;border-radius:6px;padding:16px 24px;min-width:140px;}\n");
        sb.append(".card-title{font-size:10px;color:#8b949e;letter-spacing:1px;margin-bottom:6px;}\n");
        sb.append(".card-value{font-size:28px;font-weight:bold;}\n");
        sb.append(".critical{color:#f85149;border-color:#f85149;}\n");
        sb.append(".warning{color:#f0883e;border-color:#f0883e;}\n");
        sb.append(".normal{color:#3fb950;border-color:#3fb950;}\n");
        sb.append(".cyan{color:#00fff5;}\n");
        sb.append("table{width:100%;border-collapse:collapse;font-size:12px;background:#0d1117;}\n");
        sb.append("th{background:#161b22;color:#00fff5;padding:10px 12px;text-align:left;border-bottom:2px solid #30363d;font-size:11px;letter-spacing:1px;}\n");
        sb.append("td{padding:9px 12px;border-bottom:1px solid #21262d;color:#c9d1d9;}\n");
        sb.append("tr:hover td{background:#1c2128;}\n");
        sb.append(".badge{padding:3px 8px;border-radius:3px;font-size:10px;font-weight:bold;}\n");
        sb.append(".badge-critical{background:#f8514922;color:#f85149;border:1px solid #f85149;}\n");
        sb.append(".badge-warning{background:#f0883e22;color:#f0883e;border:1px solid #f0883e;}\n");
        sb.append(".badge-normal{background:#3fb95022;color:#3fb950;border:1px solid #3fb950;}\n");
        sb.append(".section{background:#161b22;border:1px solid #30363d;border-radius:6px;padding:20px;margin-bottom:24px;}\n");
        sb.append(".section-title{color:#ff6b35;font-size:14px;font-weight:bold;margin:0 0 14px;}\n");
        sb.append("footer{text-align:center;color:#484f58;font-size:11px;margin-top:32px;border-top:1px solid #30363d;padding-top:16px;}\n");
        sb.append("</style></head><body>\n");

        // Header
        sb.append("<div class='header'>\n");
        sb.append("<h1 class='title'>🔥 THERMAL PANEL ANOMALY DETECTION REPORT</h1>\n");
        sb.append("<p class='subtitle'>ELECTRICAL PANEL MONITORING SYSTEM</p>\n");
        sb.append("<p class='meta'>Generated: ").append(reportTime)
          .append(" &nbsp;|&nbsp; Operator: ").append(user)
          .append(" &nbsp;|&nbsp; Total Records: ").append(results.size()).append("</p>\n");
        sb.append("</div>\n");

        // Summary cards
        sb.append("<div class='cards'>\n");
        sb.append("<div class='card'><div class='card-title'>TOTAL ANALYZED</div><div class='card-value cyan'>")
          .append(results.size()).append("</div></div>\n");
        sb.append("<div class='card critical'><div class='card-title'>CRITICAL</div><div class='card-value'>")
          .append(critical).append("</div></div>\n");
        sb.append("<div class='card warning'><div class='card-title'>WARNING</div><div class='card-value'>")
          .append(warning).append("</div></div>\n");
        sb.append("<div class='card normal'><div class='card-title'>NORMAL</div><div class='card-value'>")
          .append(normal).append("</div></div>\n");
        sb.append("</div>\n");

        // Fault type summary
        if (!faultTypes.isEmpty()) {
            sb.append("<div class='section'>\n");
            sb.append("<h2 class='section-title'>⚡ FAULT TYPE SUMMARY</h2>\n");
            sb.append("<table><tr><th>FAULT TYPE</th><th>COUNT</th></tr>\n");
            faultTypes.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .forEach(e -> sb.append("<tr><td>").append(e.getKey())
                            .append("</td><td>").append(e.getValue()).append("</td></tr>\n"));
            sb.append("</table></div>\n");
        }

        // Detection history table
        sb.append("<div class='section'>\n");
        sb.append("<h2 class='section-title'>📋 DETECTION HISTORY</h2>\n");
        sb.append("<table>\n");
        sb.append("<tr><th>#</th><th>PANEL ID</th><th>FILENAME</th><th>SEVERITY</th>");
        sb.append("<th>FAULTS</th><th>PRIMARY FAULT</th><th>MAX TEMP</th><th>TIMESTAMP</th></tr>\n");

        int idx = 1;
        for (Result r : results) {
            String sev = r.getSeverity().toUpperCase();
            String badgeClass = switch (sev) {
                case "CRITICAL" -> "badge-critical";
                case "WARNING"  -> "badge-warning";
                default         -> "badge-normal";
            };
            sb.append("<tr>")
              .append("<td>").append(idx++).append("</td>")
              .append("<td>").append(r.getPanelId()).append("</td>")
              .append("<td>").append(r.getFilename()).append("</td>")
              .append("<td><span class='badge ").append(badgeClass).append("'>").append(sev).append("</span></td>")
              .append("<td>").append(r.getFaultCount()).append("</td>")
              .append("<td>").append(r.getPrimaryFaultType()).append("</td>")
              .append("<td>").append(String.format("%.1f°C", r.getMaxTemperature())).append("</td>")
              .append("<td>").append(r.getTime() != null ? r.getTime().format(FMT) : "—").append("</td>")
              .append("</tr>\n");
        }
        sb.append("</table></div>\n");

        sb.append("<footer>Thermal Panel Anomaly Detection System &nbsp;|&nbsp; ")
          .append("Report generated by ThermalDash v1.0 &nbsp;|&nbsp; ")
          .append(reportTime).append("</footer>\n");
        sb.append("</body></html>\n");

        try (FileWriter fw = new FileWriter(outputFile)) {
            fw.write(sb.toString());
        }
    }
}
