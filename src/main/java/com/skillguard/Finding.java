package com.skillguard;

import java.nio.file.Path;

public final class Finding {
    public final String ruleId;
    public final String category;
    public final Severity severity;
    public final String skillName;
    public final Path file;
    public final int line;
    public final String message;
    public final String evidence;
    public final String recommendation;
    public final double confidence;

    public Finding(
            String ruleId,
            String category,
            Severity severity,
            String skillName,
            Path file,
            int line,
            String message,
            String evidence,
            String recommendation,
            double confidence) {
        this.ruleId = ruleId;
        this.category = category;
        this.severity = severity;
        this.skillName = skillName;
        this.file = file;
        this.line = line;
        this.message = message;
        this.evidence = evidence == null ? "" : evidence.trim();
        this.recommendation = recommendation;
        this.confidence = confidence;
    }
}
