package de.tum.cit.aet.lanyard.enforcement;

/** Starts the re-queue of failed GitHub changes outside its daily schedule. */
public interface ReconciliationTrigger {

    boolean requeueNow();
}
