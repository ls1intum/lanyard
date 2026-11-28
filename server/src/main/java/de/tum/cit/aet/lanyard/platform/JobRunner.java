package de.tum.cit.aet.lanyard.platform;

public interface JobRunner {
    boolean run(String name, Runnable work);
    void purgeOldRuns();
}
