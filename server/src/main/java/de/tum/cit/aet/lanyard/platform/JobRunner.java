package de.tum.cit.aet.lanyard.platform;

/** Runs a scheduled job at most once at a time across all application server instances. */
public interface JobRunner {

    boolean run(String name, Runnable work);

    void purgeOldRuns();
}
