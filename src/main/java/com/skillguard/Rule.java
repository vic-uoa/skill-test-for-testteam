package com.skillguard;

import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Pattern;

public final class Rule {
    public final String id;
    public final String category;
    public final Severity severity;
    public final Pattern pattern;
    public final String message;
    public final String recommendation;
    public final double confidence;

    public Rule(String id, String category, Severity severity, String regex, String message, String recommendation, double confidence) {
        this.id = id;
        this.category = category;
        this.severity = severity;
        this.pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
        this.message = message;
        this.recommendation = recommendation;
        this.confidence = confidence;
    }

    public Optional<Finding> match(String skillName, Path file, int line, String text) {
        if (!pattern.matcher(text).find()) {
            return Optional.empty();
        }
        return Optional.of(new Finding(id, category, severity, skillName, file, line, message, text, recommendation, confidence));
    }
}

