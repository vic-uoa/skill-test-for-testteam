package com.skillguard;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public final class ReportWriter {
    private ReportWriter() {
    }

    public static String console(ScanSummary summary) {
        StringBuilder out = new StringBuilder();
        out.append("SkillGuard 安全扫描报告\n");
        out.append("根目录: ").append(summary.root).append('\n');
        out.append("Skill 数量: ").append(summary.reports.size()).append('\n');
        out.append("扫描文件数: ").append(summary.totalFiles()).append('\n');
        out.append("问题数量: ").append(summary.totalFindings()).append('\n');
        out.append("整体风险: ").append(summary.riskLevel()).append("\n\n");

        Map<Severity, Integer> counts = summary.counts();
        out.append("汇总: ");
        out.append("critical=").append(counts.get(Severity.CRITICAL)).append(", ");
        out.append("high=").append(counts.get(Severity.HIGH)).append(", ");
        out.append("medium=").append(counts.get(Severity.MEDIUM)).append(", ");
        out.append("low=").append(counts.get(Severity.LOW)).append('\n');

        for (SkillReport report : summary.reports) {
            out.append("\n== ").append(report.skillName).append(" ==\n");
            out.append("综合分=").append(report.totalScore)
                    .append(" 安全分=").append(report.safetyScore)
                    .append(" 结构分=").append(report.structureScore)
                    .append(" 测试适配分=").append(report.testFitnessScore)
                    .append(" 风险=").append(report.riskLevel)
                    .append(" 文件数=").append(report.filesScanned)
                    .append('\n');

            report.findings.stream()
                    .sorted(Comparator.comparing((Finding f) -> f.severity.rank()).reversed().thenComparing(f -> f.ruleId))
                    .forEach(finding -> {
                        out.append("[")
                                .append(finding.severity)
                                .append("] ")
                                .append(finding.ruleId)
                                .append(" ")
                                .append(finding.message)
                                .append('\n');
                        out.append("  位置: ")
                                .append(displayPath(finding.file, finding.skillName))
                                .append(finding.line > 0 ? ":" + finding.line : "")
                                .append('\n');
                        if (!finding.evidence.trim().isEmpty()) {
                            out.append("  证据: ").append(trim(finding.evidence, 180)).append('\n');
                        }
                        out.append("  建议: ").append(finding.recommendation).append('\n');
                    });
        }
        return out.toString();
    }

    public static String json(ScanSummary summary) {
        StringBuilder out = new StringBuilder();
        out.append("{\n");
        field(out, 1, "root", summary.root.toString(), true);
        field(out, 1, "skills_scanned", summary.reports.size(), true);
        field(out, 1, "files_scanned", summary.totalFiles(), true);
        field(out, 1, "total_findings", summary.totalFindings(), true);
        field(out, 1, "risk_level", summary.riskLevel().name().toLowerCase(), true);
        out.append("  \"skills\": [\n");
        for (int i = 0; i < summary.reports.size(); i++) {
            SkillReport report = summary.reports.get(i);
            out.append("    {\n");
            field(out, 3, "name", report.skillName, true);
            field(out, 3, "path", report.skillPath.toString(), true);
            field(out, 3, "risk_level", report.riskLevel.name().toLowerCase(), true);
            field(out, 3, "score", report.totalScore, true);
            field(out, 3, "safety_score", report.safetyScore, true);
            field(out, 3, "structure_score", report.structureScore, true);
            field(out, 3, "test_fitness_score", report.testFitnessScore, true);
            field(out, 3, "files_scanned", report.filesScanned, true);
            out.append("      \"findings\": [\n");
            for (int j = 0; j < report.findings.size(); j++) {
                Finding f = report.findings.get(j);
                out.append("        {\n");
                field(out, 5, "rule_id", f.ruleId, true);
                field(out, 5, "category", f.category, true);
                field(out, 5, "severity", f.severity.name().toLowerCase(), true);
                field(out, 5, "file", displayPath(f.file, f.skillName), true);
                field(out, 5, "line", f.line, true);
                field(out, 5, "message", f.message, true);
                field(out, 5, "evidence", f.evidence, true);
                field(out, 5, "recommendation", f.recommendation, true);
                field(out, 5, "confidence", f.confidence, false);
                out.append("        }").append(j + 1 < report.findings.size() ? "," : "").append('\n');
            }
            out.append("      ]\n");
            out.append("    }").append(i + 1 < summary.reports.size() ? "," : "").append('\n');
        }
        out.append("  ]\n");
        out.append("}\n");
        return out.toString();
    }

    public static String html(ScanSummary summary) {
        Map<Severity, Integer> counts = summary.counts();
        StringBuilder out = new StringBuilder();
        out.append("<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">");
        out.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">");
        out.append("<title>SkillGuard 安全扫描报告</title>");
        out.append("<style>");
        out.append("body{margin:0;font-family:Arial,'Microsoft YaHei',sans-serif;background:#f6f8fb;color:#172033}\n");
        out.append("header{background:#12213f;color:white;padding:28px 36px}\n");
        out.append("h1{margin:0 0 8px;font-size:28px} h2{margin:26px 0 12px;font-size:20px}\n");
        out.append("main{padding:24px 36px;max-width:1280px;margin:0 auto}\n");
        out.append(".sub{color:#c9d6ef}.grid{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:14px}\n");
        out.append(".card{background:white;border:1px solid #dfe5ef;border-radius:8px;padding:16px;box-shadow:0 1px 2px rgba(16,24,40,.04)}\n");
        out.append(".num{font-size:28px;font-weight:700;margin-top:6px}.label{color:#5f6f89;font-size:13px}\n");
        out.append(".risk{display:inline-block;border-radius:999px;padding:4px 10px;font-weight:700;font-size:12px}\n");
        out.append(".CRITICAL{background:#fee2e2;color:#991b1b}.HIGH{background:#ffedd5;color:#9a3412}\n");
        out.append(".MEDIUM{background:#fef9c3;color:#854d0e}.LOW{background:#e0f2fe;color:#075985}.INFO{background:#dcfce7;color:#166534}\n");
        out.append("table{width:100%;border-collapse:collapse;background:white;border:1px solid #dfe5ef;border-radius:8px;overflow:hidden}\n");
        out.append("th,td{padding:10px 12px;border-bottom:1px solid #e7ecf3;text-align:left;vertical-align:top;font-size:13px}\n");
        out.append("th{background:#eef3fb;color:#34405a}.bar{height:8px;background:#e5e7eb;border-radius:999px;overflow:hidden}\n");
        out.append(".fill{height:100%;background:#2563eb}.finding{margin-bottom:10px}.evidence{font-family:Consolas,monospace;background:#f3f4f6;padding:8px;border-radius:6px}\n");
        out.append(".section-note{color:#5f6f89;margin:0 0 12px}.footer{color:#6b7280;font-size:12px;margin:28px 0}\n");
        out.append(".filters{display:flex;gap:14px;align-items:end;margin:22px 0}.filters label{display:block;font-size:12px;color:#5f6f89;margin-bottom:6px}.filters select{min-width:220px;padding:8px 10px;border:1px solid #cbd5e1;border-radius:6px;background:white}.hidden{display:none!important}\n");
        out.append("@media(max-width:900px){.grid{grid-template-columns:1fr 1fr}main{padding:18px}header{padding:22px}}\n");
        out.append("</style></head><body>");
        out.append("<header><h1>SkillGuard 安全扫描报告</h1><div class=\"sub\">面向银行测试团队的 Agent Skill 安全、质量与测试适配评估</div></header>");
        out.append("<main>");
        out.append("<section class=\"grid\">");
        metric(out, "整体风险", "<span class=\"risk " + summary.riskLevel() + "\">" + summary.riskLevel() + "</span>");
        metric(out, "Skill 数量", String.valueOf(summary.reports.size()));
        metric(out, "扫描文件数", String.valueOf(summary.totalFiles()));
        metric(out, "问题数量", String.valueOf(summary.totalFindings()));
        out.append("</section>");

        out.append("<section class=\"card filters\"><div><label for=\"skillFilter\">按 Skill 筛选</label><select id=\"skillFilter\" onchange=\"applyFilters(true)\"><option value=\"\">全部 Skill</option>");
        for (SkillReport report : summary.reports) {
            out.append("<option value=\"").append(esc(report.skillName)).append("\">").append(esc(report.skillName)).append("</option>");
        }
        out.append("</select></div><div><label for=\"severityFilter\">按风险等级筛选</label><select id=\"severityFilter\" onchange=\"applyFilters(false)\">")
                .append("<option value=\"\">全部等级</option>")
                .append("<option value=\"CRITICAL\">CRITICAL</option>")
                .append("<option value=\"HIGH\">HIGH</option>")
                .append("<option value=\"MEDIUM\">MEDIUM</option>")
                .append("<option value=\"LOW\">LOW</option>")
                .append("<option value=\"INFO\">INFO</option>")
                .append("</select></div></section>");

        out.append("<h2>风险分布</h2><section class=\"grid\">");
        metric(out, "严重", String.valueOf(counts.get(Severity.CRITICAL)));
        metric(out, "高危", String.valueOf(counts.get(Severity.HIGH)));
        metric(out, "中危", String.valueOf(counts.get(Severity.MEDIUM)));
        metric(out, "低危", String.valueOf(counts.get(Severity.LOW)));
        out.append("</section>");

        out.append("<h2>Skill 评分概览</h2><table><thead><tr><th>Skill</th><th>风险</th><th>综合分</th><th>安全分</th><th>结构分</th><th>测试适配分</th><th>问题数</th></tr></thead><tbody>");
        for (SkillReport report : summary.reports) {
            out.append("<tr><td>").append(esc(report.skillName)).append("</td><td><span class=\"risk ")
                    .append(report.riskLevel).append("\">").append(report.riskLevel).append("</span></td><td>")
                    .append(score(report.totalScore)).append("</td><td>").append(score(report.safetyScore))
                    .append("</td><td>").append(score(report.structureScore)).append("</td><td>")
                    .append(score(report.testFitnessScore)).append("</td><td>").append(report.findings.size()).append("</td></tr>");
        }
        out.append("</tbody></table>");

        out.append("<h2>处置建议</h2><div class=\"card\"><p class=\"section-note\">建议优先处理 CRITICAL 和 HIGH 问题。银行真实测试团队落地时，应把生产环境连接、客户敏感信息、远程脚本执行、数据库破坏性操作设为强阻断项。</p>");
        out.append("<ul><li>接入 CI 时建议使用 <code>--fail-on high</code>。</li><li>外联、下载执行、访问浏览器真实 profile 应要求人工审批。</li><li>测试数据应使用合成或脱敏数据，禁止在 Skill 和 fixture 中沉淀真实客户信息。</li></ul></div>");

        out.append("<h2>问题明细</h2>");
        for (SkillReport report : summary.reports) {
            out.append("<div class=\"card skill-card\" data-skill=\"").append(esc(report.skillName)).append("\"><h3>").append(esc(report.skillName)).append(" <span class=\"risk ")
                    .append(report.riskLevel).append("\">").append(report.riskLevel).append("</span></h3>");
            if (report.findings.isEmpty()) {
                out.append("<p>未发现明显风险。</p>");
            } else {
                out.append("<table><thead><tr><th>等级</th><th>规则</th><th>位置</th><th>说明与证据</th><th>建议</th></tr></thead><tbody>");
                report.findings.stream()
                        .sorted(Comparator.comparing((Finding f) -> f.severity.rank()).reversed().thenComparing(f -> f.ruleId))
                        .forEach(f -> out.append("<tr class=\"finding-row\" data-severity=\"").append(f.severity).append("\"><td><span class=\"risk ").append(f.severity).append("\">").append(f.severity)
                                .append("</span></td><td>").append(esc(f.ruleId)).append("<br><small>").append(esc(f.category))
                                .append("</small></td><td>").append(esc(displayPath(f.file, f.skillName))).append(f.line > 0 ? ":" + f.line : "")
                                .append("</td><td><div class=\"finding\">").append(esc(f.message)).append("</div><div class=\"evidence\">")
                                .append(esc(trim(f.evidence, 260))).append("</div></td><td>").append(esc(f.recommendation)).append("</td></tr>"));
                out.append("</tbody></table>");
            }
            out.append("</div>");
        }
        out.append("<div class=\"footer\">本报告由 SkillGuard 静态扫描生成。静态扫描不能替代代码评审、沙箱试运行和安全测试。</div>");
        out.append("<script>");
        out.append("function applyFilters(scrollToFirst){");
        out.append("var skill=document.getElementById('skillFilter').value;");
        out.append("var sev=document.getElementById('severityFilter').value;");
        out.append("var first=null;");
        out.append("document.querySelectorAll('.skill-card').forEach(function(card){");
        out.append("var skillOk=!skill||card.getAttribute('data-skill')===skill;");
        out.append("var visibleRows=0;");
        out.append("card.querySelectorAll('.finding-row').forEach(function(row){");
        out.append("var sevOk=!sev||row.getAttribute('data-severity')===sev;");
        out.append("var show=skillOk&&sevOk;");
        out.append("row.classList.toggle('hidden',!show);");
        out.append("if(show){visibleRows++;}");
        out.append("});");
        out.append("var showCard=skillOk&&(!sev||visibleRows>0||card.querySelectorAll('.finding-row').length===0);");
        out.append("card.classList.toggle('hidden',!showCard);");
        out.append("if(showCard&&!first){first=card;}");
        out.append("});");
        out.append("if(scrollToFirst&&first){first.scrollIntoView({behavior:'smooth',block:'start'});}");
        out.append("}");
        out.append("</script>");
        out.append("</main></body></html>");
        return out.toString();
    }

    public static byte[] pdf(ScanSummary summary) {
        Map<Severity, Integer> counts = summary.counts();
        PdfDoc doc = new PdfDoc();
        doc.title("SkillGuard 安全扫描审计报告");
        doc.subtitle("面向银行测试团队的 Agent Skill 准入评估");
        doc.kvTable(new String[][]{
                {"扫描根目录", summary.root.toString()},
                {"整体风险", summary.riskLevel().name()},
                {"Skill 数量", String.valueOf(summary.reports.size())},
                {"扫描文件数", String.valueOf(summary.totalFiles())},
                {"问题数量", String.valueOf(summary.totalFindings())}
        });

        doc.section("风险分布");
        doc.table(new String[]{"等级", "数量", "处置建议"}, new int[]{90, 70, 340}, Arrays.asList(
                new String[]{"CRITICAL", String.valueOf(counts.get(Severity.CRITICAL)), "强阻断，必须完成修复或例外审批"},
                new String[]{"HIGH", String.valueOf(counts.get(Severity.HIGH)), "建议阻断，需安全测试或负责人复核"},
                new String[]{"MEDIUM", String.valueOf(counts.get(Severity.MEDIUM)), "纳入整改计划，评估误报与业务必要性"},
                new String[]{"LOW", String.valueOf(counts.get(Severity.LOW)), "发布前清理，保持 Skill 可维护"}
        ));

        doc.section("Skill 评分概览");
        List<String[]> scoreRows = new ArrayList<>();
        for (SkillReport report : summary.reports) {
            scoreRows.add(new String[]{
                    report.skillName,
                    report.riskLevel.name(),
                    String.valueOf(report.totalScore),
                    String.valueOf(report.safetyScore),
                    String.valueOf(report.structureScore),
                    String.valueOf(report.testFitnessScore),
                    String.valueOf(report.findings.size())
            });
        }
        doc.table(new String[]{"Skill", "风险", "综合", "安全", "结构", "测试", "问题"}, new int[]{125, 75, 50, 50, 50, 50, 50}, scoreRows);

        doc.section("高优先级问题清单");
        List<String[]> findingRows = new ArrayList<>();
        summary.reports.stream()
                .flatMap(r -> r.findings.stream())
                .filter(f -> f.severity.rank() >= Severity.HIGH.rank())
                .sorted(Comparator.comparing((Finding f) -> f.severity.rank()).reversed())
                .limit(30)
                .forEach(f -> findingRows.add(new String[]{
                        f.severity.name(),
                        f.ruleId,
                        f.skillName,
                        f.message,
                        displayPath(f.file, f.skillName) + (f.line > 0 ? ":" + f.line : "")
                }));
        doc.table(new String[]{"等级", "规则", "Skill", "问题说明", "位置"}, new int[]{62, 62, 92, 156, 128}, findingRows);

        doc.section("银行测试团队落地建议");
        doc.paragraph("建议将生产环境连接、客户敏感信息、远程脚本执行、破坏性数据库操作设为强阻断项。HTML 报告用于逐项复核，PDF 报告用于准入审批和审计归档。");
        doc.paragraph("静态扫描不能替代代码评审、沙箱试运行和安全测试；所有高风险 Skill 应在无真实凭据、无生产网络访问的隔离环境中验证。");
        return doc.toPdf();
    }

    private static String displayPath(Path path, String skillName) {
        if (path == null) {
            return "";
        }
        String normalized = path.toString().replace('\\', '/');
        if (skillName != null && !skillName.trim().isEmpty()) {
            String marker = "/" + skillName + "/";
            int index = normalized.lastIndexOf(marker);
            if (index >= 0) {
                return normalized.substring(index + 1);
            }
            if (normalized.endsWith("/" + skillName)) {
                return skillName;
            }
        }
        return path.getFileName() == null ? normalized : path.getFileName().toString();
    }

    private static void metric(StringBuilder out, String label, String value) {
        out.append("<div class=\"card\"><div class=\"label\">").append(esc(label)).append("</div><div class=\"num\">")
                .append(value).append("</div></div>");
    }

    private static String score(int value) {
        return "<div>" + value + "</div><div class=\"bar\"><div class=\"fill\" style=\"width:" + value + "%\"></div></div>";
    }

    private static String esc(String value) {
        return value == null ? "" : value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String trim(String text, int max) {
        String oneLine = text.replace('\t', ' ').replaceAll("\\s+", " ").trim();
        return oneLine.length() <= max ? oneLine : oneLine.substring(0, max - 3) + "...";
    }

    private static void field(StringBuilder out, int indent, String name, String value, boolean comma) {
        appendSpaces(out, indent).append('"').append(escape(name)).append("\": \"").append(escape(value)).append('"');
        out.append(comma ? ",\n" : "\n");
    }

    private static void field(StringBuilder out, int indent, String name, int value, boolean comma) {
        appendSpaces(out, indent).append('"').append(escape(name)).append("\": ").append(value);
        out.append(comma ? ",\n" : "\n");
    }

    private static void field(StringBuilder out, int indent, String name, double value, boolean comma) {
        appendSpaces(out, indent).append('"').append(escape(name)).append("\": ").append(String.format(java.util.Locale.ROOT, "%.2f", value));
        out.append(comma ? ",\n" : "\n");
    }

    private static StringBuilder appendSpaces(StringBuilder out, int indent) {
        for (int i = 0; i < Math.max(0, indent); i++) {
            out.append("  ");
        }
        return out;
    }

    private static String escape(String value) {
        return value == null ? "" : value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static byte[] writePdf(List<String> pageStreams) {
        List<byte[]> objects = new ArrayList<>();
        objects.add("<< /Type /Catalog /Pages 2 0 R >>".getBytes(StandardCharsets.ISO_8859_1));
        StringBuilder kids = new StringBuilder("[");
        int firstPageObj = 4;
        for (int i = 0; i < pageStreams.size(); i++) {
            kids.append(firstPageObj + i * 2).append(" 0 R ");
        }
        kids.append("]");
        objects.add(("<< /Type /Pages /Kids " + kids + " /Count " + pageStreams.size() + " >>").getBytes(StandardCharsets.ISO_8859_1));
        objects.add(("<< /Type /Font /Subtype /Type0 /BaseFont /STSong-Light /Encoding /UniGB-UCS2-H "
                + "/DescendantFonts [<< /Type /Font /Subtype /CIDFontType0 /BaseFont /STSong-Light "
                + "/CIDSystemInfo << /Registry (Adobe) /Ordering (GB1) /Supplement 2 >> >>] >>").getBytes(StandardCharsets.ISO_8859_1));

        for (int i = 0; i < pageStreams.size(); i++) {
            int pageObj = firstPageObj + i * 2;
            int contentObj = pageObj + 1;
            objects.add(("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + contentObj + " 0 R >>")
                    .getBytes(StandardCharsets.ISO_8859_1));
            String stream = pageStreams.get(i);
            byte[] streamBytes = stream.getBytes(StandardCharsets.ISO_8859_1);
            objects.add(("<< /Length " + streamBytes.length + " >>\nstream\n" + stream + "\nendstream")
                    .getBytes(StandardCharsets.ISO_8859_1));
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (int i = 0; i < objects.size(); i++) {
            offsets.add(out.size());
            writeAscii(out, (i + 1) + " 0 obj\n");
            writeBytes(out, objects.get(i));
            writeAscii(out, "\nendobj\n");
        }
        int xref = out.size();
        writeAscii(out, "xref\n0 " + (objects.size() + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int offset : offsets) {
            writeAscii(out, String.format(Locale.ROOT, "%010d 00000 n \n", offset));
        }
        writeAscii(out, "trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static String hexUtf16(String text) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_16BE);
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            hex.append(String.format(Locale.ROOT, "%02X", b & 0xff));
        }
        return hex.toString();
    }

    private static List<String> wrap(String text, int maxChars) {
        List<String> result = new ArrayList<>();
        String value = text == null ? "" : text;
        while (value.length() > maxChars) {
            result.add(value.substring(0, maxChars));
            value = "  " + value.substring(maxChars);
        }
        result.add(value);
        return result;
    }

    private static void writeAscii(ByteArrayOutputStream out, String value) {
        writeBytes(out, value.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static void writeBytes(ByteArrayOutputStream out, byte[] bytes) {
        out.write(bytes, 0, bytes.length);
    }

    private static final class PdfDoc {
        private static final int PAGE_W = 595;
        private static final int PAGE_H = 842;
        private static final int LEFT = 46;
        private static final int TOP = 790;
        private static final int BOTTOM = 54;

        private final List<StringBuilder> pages = new ArrayList<>();
        private StringBuilder content = new StringBuilder();
        private int y = TOP;

        PdfDoc() {
            pages.add(content);
        }

        void title(String text) {
            text(text, LEFT, y, 22);
            y -= 30;
        }

        void subtitle(String text) {
            text(text, LEFT, y, 11);
            y -= 30;
        }

        void section(String text) {
            ensure(34);
            y -= 8;
            text(text, LEFT, y, 15);
            line(LEFT, y - 7, PAGE_W - LEFT, y - 7);
            y -= 24;
        }

        void paragraph(String text) {
            for (String line : wrap(text, 54)) {
                ensure(18);
                text(line, LEFT, y, 10);
                y -= 16;
            }
            y -= 4;
        }

        void kvTable(String[][] rows) {
            table(new String[]{"项目", "内容"}, new int[]{110, 390}, Arrays.asList(rows));
        }

        void table(String[] headers, int[] widths, List<String[]> rows) {
            int rowHeight = 28;
            ensure(rowHeight * 2);
            drawRow(headers, widths, true, rowHeight);
            for (String[] row : rows) {
                ensure(rowHeight);
                drawRow(row, widths, false, rowHeight);
            }
            y -= 12;
        }

        byte[] toPdf() {
            int total = pages.size();
            for (int i = 0; i < total; i++) {
                StringBuilder page = pages.get(i);
                text(page, "第 " + (i + 1) + " / " + total + " 页", PAGE_W - 110, 30, 9);
            }
            List<String> streams = pages.stream().map(StringBuilder::toString).collect(Collectors.toList());
            return writePdf(streams);
        }

        private void drawRow(String[] cells, int[] widths, boolean header, int height) {
            int x = LEFT;
            rect(LEFT, y - height + 8, sum(widths), height);
            for (int i = 0; i < widths.length; i++) {
                if (i > 0) {
                    line(x, y + 8, x, y - height + 8);
                }
                String cell = i < cells.length ? cells[i] : "";
                int chars = Math.max(4, widths[i] / 10);
                List<String> wrapped = wrap(cell, chars);
                int textY = y - 8;
                int maxLines = header ? 1 : 2;
                for (int j = 0; j < Math.min(maxLines, wrapped.size()); j++) {
                    String value = wrapped.get(j);
                    if (j == maxLines - 1 && wrapped.size() > maxLines) {
                        value = value.length() > 2 ? value.substring(0, Math.max(1, value.length() - 1)) + "…" : value;
                    }
                    text(value, x + 5, textY - (j * 11), header ? 10 : 9);
                }
                x += widths[i];
            }
            y -= height;
        }

        private void ensure(int needed) {
            if (y - needed < BOTTOM) {
                content = new StringBuilder();
                pages.add(content);
                y = TOP;
            }
        }

        private void text(String value, int x, int y, int size) {
            text(content, value, x, y, size);
        }

        private void text(StringBuilder page, String value, int x, int y, int size) {
            page.append("BT\n/F1 ").append(size).append(" Tf\n")
                    .append(x).append(" ").append(y).append(" Td\n<")
                    .append(hexUtf16(value)).append("> Tj\nET\n");
        }

        private void line(int x1, int y1, int x2, int y2) {
            content.append(x1).append(" ").append(y1).append(" m ")
                    .append(x2).append(" ").append(y2).append(" l S\n");
        }

        private void rect(int x, int y, int w, int h) {
            content.append(x).append(" ").append(y).append(" ").append(w).append(" ").append(h).append(" re S\n");
        }

        private int sum(int[] values) {
            int sum = 0;
            for (int value : values) {
                sum += value;
            }
            return sum;
        }
    }
}
