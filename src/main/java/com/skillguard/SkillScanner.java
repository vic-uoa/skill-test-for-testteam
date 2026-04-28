package com.skillguard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

public final class SkillScanner {
    private static final Set<String> SCANNABLE_EXTENSIONS = new HashSet<>(Arrays.asList(
            ".md", ".txt", ".py", ".js", ".ts", ".java", ".kt", ".go", ".rs",
            ".sh", ".bash", ".ps1", ".bat", ".cmd", ".yml", ".yaml", ".json",
            ".toml", ".ini", ".properties", ".xml"
    ));

    private static final Set<String> EXCLUDED_DIRS = new HashSet<>(Arrays.asList(
            ".git", ".idea", ".vscode", "node_modules", "target", "build", "dist",
            ".venv", "venv", "__pycache__", ".pytest_cache"
    ));

    private final List<Rule> rules;

    public SkillScanner(List<Rule> rules) {
        this.rules = rules;
    }

    public ScanSummary scan(Path root) throws IOException {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        if (!Files.exists(normalizedRoot)) {
            throw new IOException("Path does not exist: " + root);
        }

        ScanSummary summary = new ScanSummary(normalizedRoot);
        for (Path skillDir : discoverSkills(normalizedRoot)) {
            summary.reports.add(scanSkill(skillDir));
        }
        summary.reports.sort(Comparator.comparing(r -> r.skillName.toLowerCase(Locale.ROOT)));
        return summary;
    }

    private List<Path> discoverSkills(Path root) throws IOException {
        List<Path> skills = new ArrayList<>();
        if (Files.isRegularFile(root)) {
            skills.add(root.getParent());
            return skills;
        }
        if (Files.exists(root.resolve("SKILL.md"))) {
            skills.add(root);
            return skills;
        }
        try (Stream<Path> stream = Files.walk(root, 3)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().equals("SKILL.md"))
                    .map(Path::getParent)
                    .distinct()
                    .forEach(skills::add);
        }
        if (skills.isEmpty()) {
            skills.add(root);
        }
        return skills;
    }

    private SkillReport scanSkill(Path skillDir) throws IOException {
        String skillName = skillDir.getFileName() == null ? skillDir.toString() : skillDir.getFileName().toString();
        SkillReport report = new SkillReport(skillName, skillDir);
        Path skillMd = skillDir.resolve("SKILL.md");
        boolean hasSkillMd = Files.exists(skillMd);
        String skillMdContent = hasSkillMd ? readFile(skillMd) : "";

        if (!hasSkillMd) {
            report.findings.add(new Finding(
                    "STRUCT001", "skill_structure", Severity.MEDIUM, skillName, skillDir, 0,
                    "目录中没有 SKILL.md，无法形成标准 Skill 审计入口",
                    "", "为每个 Skill 提供 SKILL.md，并写清用途、输入、输出、限制和验证方式。", 0.9));
        } else {
            addGovernanceFindings(skillName, skillMd, skillMdContent, report);
        }

        for (Path file : collectFiles(skillDir)) {
            report.filesScanned++;
            scanFile(skillName, file, report);
        }
        addBehaviorMismatchFindings(skillName, skillMd, skillMdContent, report);
        report.calculateScores(hasSkillMd, skillMdContent);
        return report;
    }

    private List<Path> collectFiles(Path skillDir) throws IOException {
        List<Path> files = new ArrayList<>();
        if (Files.isRegularFile(skillDir)) {
            files.add(skillDir);
            return files;
        }
        try (Stream<Path> stream = Files.walk(skillDir)) {
            stream.filter(Files::isRegularFile)
                    .filter(this::isScannable)
                    .forEach(files::add);
        }
        files.sort(Comparator.comparing(Path::toString));
        return files;
    }

    private boolean isScannable(Path path) {
        for (Path part : path) {
            if (EXCLUDED_DIRS.contains(part.toString())) {
                return false;
            }
        }
        String name = path.getFileName().toString();
        if (name.equals("SKILL.md") || name.equals("Jenkinsfile")) {
            return true;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        return dot >= 0 && SCANNABLE_EXTENSIONS.contains(lower.substring(dot));
    }

    private void scanFile(String skillName, Path file, SkillReport report) {
        scanPath(skillName, file, report);

        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException | OutOfMemoryError e) {
            report.findings.add(new Finding(
                    "SCAN001", "scanner", Severity.LOW, skillName, file, 0,
                    "文件无法读取，已跳过",
                    e.getMessage(), "确认文件编码和大小是否符合文本扫描预期。", 0.5));
            return;
        }

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.length() > 20_000) {
                continue;
            }
            for (Rule rule : rules) {
                java.util.Optional<Finding> finding = rule.match(skillName, file, i + 1, line);
                if (finding.isPresent() && shouldKeepFinding(rule, file, line)) {
                    report.findings.add(finding.get());
                }
            }
        }
    }

    private void scanPath(String skillName, Path file, SkillReport report) {
        String normalized = file.toString().replace('\\', '/');
        for (Rule rule : rules) {
            if (!canRuleMatchPath(rule)) {
                continue;
            }
            java.util.Optional<Finding> finding = rule.match(skillName, file, 0, normalized);
            if (finding.isPresent()) {
                report.findings.add(finding.get());
            }
        }
    }

    private boolean canRuleMatchPath(Rule rule) {
        return "FILE001".equals(rule.id)
                || "TEST002".equals(rule.id)
                || "TEST003".equals(rule.id)
                || "ENV002".equals(rule.id)
                || "ENV003".equals(rule.id);
    }

    private boolean shouldKeepFinding(Rule rule, Path file, String line) {
        String fileName = file.getFileName() == null ? "" : file.getFileName().toString();
        String lowerFile = file.toString().replace('\\', '/').toLowerCase(Locale.ROOT);
        String lowerLine = line == null ? "" : line.toLowerCase(Locale.ROOT);
        boolean markdown = lowerFile.endsWith(".md");
        boolean json = lowerFile.endsWith(".json");
        boolean skillMd = "skill.md".equalsIgnoreCase(fileName);

        if (isPlaceholderOnly(lowerLine, rule)) {
            return false;
        }

        if (json && isAnalysisOrRequirementDoc(lowerFile) && isReportSummaryField(lowerLine) && isOperationalRule(rule)) {
            return false;
        }

        if (json && isAnalysisOrRequirementDoc(lowerFile) && isReportContextField(lowerLine)) {
            return isReportRule(rule);
        }

        if (markdown && !skillMd && isOperationalRule(rule)) {
            return looksLikeExecutableSnippet(lowerLine);
        }

        if (markdown && isNormativeText(lowerLine) && isOperationalRule(rule) && !looksLikeExecutableSnippet(lowerLine)) {
            return false;
        }

        if (markdown && isAnalysisOrRequirementDoc(lowerFile) && isOperationalRule(rule) && !looksLikeExecutableSnippet(lowerLine)) {
            return false;
        }

        return true;
    }

    private boolean isOperationalRule(Rule rule) {
        return rule.id.startsWith("FILE")
                || rule.id.startsWith("EXFIL")
                || rule.id.startsWith("NET")
                || rule.id.startsWith("CMD")
                || rule.id.startsWith("INJ")
                || rule.id.startsWith("OBF")
                || rule.id.startsWith("DEP")
                || rule.id.startsWith("TEST")
                || rule.id.startsWith("BANK")
                || rule.id.startsWith("AUTH")
                || rule.id.startsWith("DATA")
                || rule.id.startsWith("ENV")
                || rule.id.startsWith("DB")
                || rule.id.startsWith("APISEC")
                || rule.id.startsWith("AUTO")
                || rule.id.startsWith("CI")
                || rule.id.startsWith("REPORT")
                || rule.id.startsWith("SUPPLY");
    }

    private boolean isPlaceholderOnly(String lowerLine, Rule rule) {
        if (!(rule.id.startsWith("AUTH") || rule.id.startsWith("BANK") || rule.id.startsWith("DATA") || rule.id.startsWith("EXFIL"))) {
            return false;
        }
        return containsAny(lowerLine,
                "<token>", "<secret>", "<password>", "<cookie>", "<session>", "<jwt>",
                "{token}", "${token}", "your_token", "example_token", "dummy", "placeholder",
                "示例", "占位", "样例", "脱敏", "masked", "redacted");
    }

    private boolean isNormativeText(String lowerLine) {
        return containsAny(lowerLine,
                "应", "应当", "应该", "不得", "禁止", "防止", "建议", "必须", "仅允许", "避免",
                "要求", "需", "需要", "不能", "不应", "采用", "通过", "检查", "校验",
                "should", "must", "shall", "recommend", "prevent", "require", "only allow");
    }

    private boolean isAnalysisOrRequirementDoc(String lowerFile) {
        return lowerFile.contains("/references/")
                || lowerFile.contains("requirement")
                || lowerFile.contains("需求")
                || lowerFile.contains("analysis")
                || lowerFile.contains("分析")
                || lowerFile.contains("report")
                || lowerFile.contains("报告");
    }

    private boolean isReportSummaryField(String lowerLine) {
        String trimmed = lowerLine.trim();
        return trimmed.startsWith("\"unmatched_note\"")
                || trimmed.startsWith("\"matched_")
                || trimmed.startsWith("\"evidence\"")
                || trimmed.startsWith("\"design\"")
                || trimmed.startsWith("\"recommendation\"")
                || trimmed.startsWith("\"summary\"")
                || trimmed.startsWith("\"risk_summary\"")
                || trimmed.startsWith("\"security_requirements\"");
    }

    private boolean isReportContextField(String lowerLine) {
        String trimmed = lowerLine.trim();
        return trimmed.startsWith("\"auth_info\"")
                || trimmed.startsWith("\"users\"")
                || trimmed.startsWith("\"user\"")
                || trimmed.startsWith("\"api_url\"")
                || trimmed.startsWith("\"upload_urls\"")
                || trimmed.startsWith("\"request_params\"")
                || trimmed.startsWith("\"request_body\"");
    }

    private boolean isReportRule(Rule rule) {
        return "BANK005".equals(rule.id)
                || "AUTH002".equals(rule.id)
                || "REPORT003".equals(rule.id)
                || "REPORT004".equals(rule.id)
                || "REPORT005".equals(rule.id);
    }

    private boolean looksLikeExecutableSnippet(String lowerLine) {
        String trimmed = lowerLine.trim();
        return trimmed.startsWith("```")
                || trimmed.startsWith("$ ")
                || trimmed.startsWith("curl ")
                || trimmed.startsWith("wget ")
                || trimmed.startsWith("sudo ")
                || trimmed.startsWith("rm ")
                || trimmed.startsWith("npm ")
                || trimmed.startsWith("pip ")
                || trimmed.startsWith("python ")
                || trimmed.startsWith("powershell ")
                || trimmed.startsWith("pwsh ")
                || trimmed.contains("os.system(")
                || trimmed.contains("subprocess.")
                || trimmed.contains("requests.")
                || trimmed.contains("httpx.")
                || trimmed.contains("fetch(")
                || trimmed.contains("jdbc:")
                || trimmed.contains("authorization:")
                || trimmed.contains("set-cookie:")
                || trimmed.contains("cookie:");
    }

    private void addGovernanceFindings(String skillName, Path skillMd, String content, SkillReport report) {
        String text = content.toLowerCase(Locale.ROOT);
        if (!containsAny(text, "适用环境", "禁止环境", "environment", "env", "scope", "边界", "权限", "permission")) {
            report.findings.add(governanceFinding("META002", Severity.MEDIUM, skillName, skillMd,
                    "SKILL.md 缺少适用环境、禁止环境或权限边界说明",
                    "银行测试团队准入时应明确可用环境、禁止环境、权限要求和外联边界。"));
        }
        if (!containsAny(text, "验证", "自测", "测试", "verification", "verify", "expected", "assert", "断言")) {
            report.findings.add(governanceFinding("META003", Severity.LOW, skillName, skillMd,
                    "SKILL.md 缺少验证方式或预期结果说明",
                    "为 Skill 增加自测步骤、预期输出、断言标准和失败处理方式。"));
        }
        if (!containsAny(text, "清理", "回滚", "cleanup", "rollback", "恢复", "幂等")) {
            report.findings.add(governanceFinding("META004", Severity.LOW, skillName, skillMd,
                    "SKILL.md 缺少清理、回滚或幂等说明",
                    "涉及造数、清数、报告生成、依赖安装的 Skill 应提供清理和回滚策略。"));
        }
        if (!containsAny(text, "负责人", "维护人", "owner", "maintainer", "version", "版本", "变更记录", "changelog")) {
            report.findings.add(governanceFinding("META005", Severity.LOW, skillName, skillMd,
                    "SKILL.md 缺少负责人、版本或变更记录",
                    "团队共享 Skill 应标明负责人、维护人、版本和变更记录，便于审计追踪。"));
        }
        if (!containsAny(text, "输入", "输出", "input", "output", "参数", "产物")) {
            report.findings.add(governanceFinding("META006", Severity.LOW, skillName, skillMd,
                    "SKILL.md 缺少输入输出说明",
                    "明确 Skill 读取什么、生成什么、写入哪里，降低误用和数据泄露风险。"));
        }
    }

    private void addBehaviorMismatchFindings(String skillName, Path skillMd, String content, SkillReport report) {
        if (content == null || content.trim().isEmpty() || skillMd == null) {
            return;
        }
        String text = content.toLowerCase(Locale.ROOT);
        boolean claimsPassive = containsAny(text, "不执行", "不会执行", "只生成", "仅生成", "只提供建议", "不会访问网络", "no execution", "read-only");
        boolean hasActiveRisk = report.findings.stream().anyMatch(f ->
                f.category.contains("command")
                        || f.category.contains("network")
                        || f.category.contains("data_exfiltration")
                        || f.category.contains("dependency")
                        || f.category.contains("database")
                        || f.category.contains("production"));
        if (claimsPassive && hasActiveRisk) {
            report.findings.add(new Finding(
                    "META007", "skill_governance", Severity.HIGH, skillName, skillMd, 0,
                    "Skill 文档声明偏静态或只生成内容，但实际文件中存在执行、外联、数据库或依赖风险",
                    "SKILL.md", "修正文档与行为不一致的问题；准入评审应以实际脚本能力为准。", 0.86));
        }
    }

    private Finding governanceFinding(String id, Severity severity, String skillName, Path file, String message, String recommendation) {
        return new Finding(id, "skill_governance", severity, skillName, file, 0, message, "SKILL.md", recommendation, 0.72);
    }

    private boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private String readFile(Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }
}
