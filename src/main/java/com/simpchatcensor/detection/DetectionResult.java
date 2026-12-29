package com.simpchatcensor.detection;

import com.simpchatcensor.config.DetectionAction;

/**
 * Immutable snapshot of one detection pass.
 *
 * <p>Instances are safe to share across threads and are returned by the public
 * integration API and its events. The record components are part of that API.
 */
public record DetectionResult(
        DetectionType type,
        String detectedText,
        String rule,
        DetectionAction action,
        String detail
) {
    public static DetectionResult of(
            DetectionType type,
            String detectedText,
            String rule,
            DetectionAction action,
            String detail
    ) {
        return new DetectionResult(
                type,
                detectedText == null ? "" : detectedText,
                rule == null ? "" : rule,
                action,
                detail == null ? "" : detail
        );
    }
}
