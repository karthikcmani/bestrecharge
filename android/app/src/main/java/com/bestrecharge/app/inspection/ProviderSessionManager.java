package com.bestrecharge.app.inspection;

/**
 * ProviderSessionManager owns the lifecycle, retry budgets, timeouts, and pause/resume
 * preservation across app switches for guided provider inspection sessions.
 */
public class ProviderSessionManager {

    private static final long DEFAULT_TIMEOUT_MS = 180_000L; // 3 minutes idle ceiling
    private static final int MAX_RETRIES = 3;

    private static volatile ProviderSessionManager INSTANCE;
    private ProviderInspectionSession activeSession;
    private int retryCount = 0;
    private long lastActivityMs = 0L;

    public static ProviderSessionManager getInstance() {
        if (INSTANCE == null) {
            synchronized (ProviderSessionManager.class) {
                if (INSTANCE == null) {
                    INSTANCE = new ProviderSessionManager();
                }
            }
        }
        return INSTANCE;
    }

    private ProviderSessionManager() {}

    public synchronized ProviderInspectionSession createSession(String providerCode, String targetPackage) {
        activeSession = new ProviderInspectionSession(providerCode, targetPackage);
        retryCount = 0;
        lastActivityMs = System.currentTimeMillis();
        return activeSession;
    }

    public synchronized ProviderInspectionSession getActiveSession() {
        return activeSession;
    }

    public synchronized void recordActivity() {
        lastActivityMs = System.currentTimeMillis();
    }

    public synchronized boolean isTimedOut() {
        if (activeSession == null || !activeSession.isActive()) return false;
        return (System.currentTimeMillis() - lastActivityMs) > DEFAULT_TIMEOUT_MS;
    }

    public synchronized boolean canRetry() {
        return retryCount < MAX_RETRIES;
    }

    public synchronized int incrementRetry() {
        retryCount++;
        return retryCount;
    }

    public synchronized void pauseSession(String reason) {
        if (activeSession != null && activeSession.isActive()) {
            InspectionStateManager.getInstance().markSensitiveScreenPaused(activeSession, reason);
        }
    }

    public synchronized void resumeSession(String stageText) {
        if (activeSession != null && activeSession.status == ProviderInspectionSession.Status.PAUSED_SENSITIVE_SCREEN) {
            recordActivity();
            InspectionStateManager.getInstance().updateStage(
                    activeSession,
                    ProviderInspectionSession.Status.NAVIGATING,
                    stageText != null ? stageText : "Resuming " + activeSession.providerCode + " inspection...",
                    activeSession.progressPercent
            );
        }
    }

    public synchronized void completeSession() {
        if (activeSession != null && activeSession.isActive()) {
            InspectionStateManager.getInstance().markCompleted(activeSession);
        }
    }

    public synchronized void failSession(String reason) {
        if (activeSession != null) {
            InspectionStateManager.getInstance().markFailed(activeSession, reason);
        }
    }

    public synchronized void cancelSession() {
        if (activeSession != null && activeSession.isActive()) {
            InspectionStateManager.getInstance().markCancelled(activeSession);
        }
    }
}
