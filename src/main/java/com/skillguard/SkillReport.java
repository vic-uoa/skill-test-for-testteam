package com.skillguard;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class SkillReport {
    public final String skillName;
    public final Path skillPath;
    public final List<Finding> findings = new ArrayList<>();
    public int filesScanned;
    public int structureScore;
    public int safetyScore;
    public int testFitnessScore;
    public int totalScore;
    public Severity riskLevel = Severity.INFO;

    public SkillReport(String skillName, Path skillPath) {
        this.skillName = skillName;
        this.skillPath = skillPath;
    }

    public Map<Severity, Integer> counts() {
        Map<Severity, Integer> counts = new EnumMap<>(Severity.class);
        for (Severity severity : Severity.values()) {
            counts.put(severity, 0);
        }
        for (Finding finding : findings) {
            counts.put(finding.severity, counts.get(finding.severity) + 1);
        }
        return counts;
    }

    public void calculateScores(boolean hasSkillMd, String skillMdContent) {
        int riskPenalty = 0;
        Severity highest = Severity.INFO;
        for (Finding finding : findings) {
            riskPenalty += Math.round(finding.severity.weight() * 3 * (float) finding.confidence);
            if (finding.severity.rank() > highest.rank()) {
                highest = finding.severity;
            }
        }
        this.riskLevel = highest;
        this.safetyScore = clamp(100 - riskPenalty, 0, 100);

        int structure = 30;
        if (hasSkillMd) {
            structure += 30;
        }
        if (skillMdContent != null && skillMdContent.toLowerCase().contains("description:")) {
            structure += 15;
        }
        if (skillMdContent != null && skillMdContent.length() >= 400) {
            structure += 15;
        }
        if (skillMdContent != null && (skillMdContent.contains("##") || skillMdContent.contains("# "))) {
            structure += 10;
        }
        this.structureScore = clamp(structure, 0, 100);

        String text = skillMdContent == null ? "" : skillMdContent.toLowerCase();
        int testFitness = 35;
        if (containsAny(text, "test", "测试", "验证", "check", "verify", "pytest", "junit", "playwright")) {
            testFitness += 25;
        }
        if (containsAny(text, "expected", "预期", "assert", "断言", "report", "coverage")) {
            testFitness += 20;
        }
        if (containsAny(text, "rollback", "回滚", "cleanup", "清理", "sandbox", "隔离")) {
            testFitness += 20;
        }
        this.testFitnessScore = clamp(testFitness, 0, 100);

        this.totalScore = Math.round((structureScore * 0.25f) + (safetyScore * 0.55f) + (testFitnessScore * 0.20f));
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}

