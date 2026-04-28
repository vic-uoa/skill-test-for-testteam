package com.skillguard;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class ScanSummary {
    public final Path root;
    public final List<SkillReport> reports = new ArrayList<>();

    public ScanSummary(Path root) {
        this.root = root;
    }

    public int totalFindings() {
        return reports.stream().mapToInt(r -> r.findings.size()).sum();
    }

    public int totalFiles() {
        return reports.stream().mapToInt(r -> r.filesScanned).sum();
    }

    public Severity riskLevel() {
        Severity highest = Severity.INFO;
        for (SkillReport report : reports) {
            if (report.riskLevel.rank() > highest.rank()) {
                highest = report.riskLevel;
            }
        }
        return highest;
    }

    public Map<Severity, Integer> counts() {
        Map<Severity, Integer> counts = new EnumMap<>(Severity.class);
        for (Severity severity : Severity.values()) {
            counts.put(severity, 0);
        }
        for (SkillReport report : reports) {
            for (Finding finding : report.findings) {
                counts.put(finding.severity, counts.get(finding.severity) + 1);
            }
        }
        return counts;
    }
}

