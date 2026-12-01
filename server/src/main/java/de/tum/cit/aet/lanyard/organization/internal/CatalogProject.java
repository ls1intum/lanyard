package de.tum.cit.aet.lanyard.organization.internal;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "project")
class CatalogProject extends AssignedIdEntity<UUID> {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false)
    private boolean acceptsRequests;

    protected CatalogProject() {
    }

    CatalogProject(UUID id, UUID organizationId, String name, String description, boolean acceptsRequests) {
        this.id = id;
        this.organizationId = organizationId;
        this.name = name;
        this.description = description;
        this.acceptsRequests = acceptsRequests;
    }

    @Override
    public UUID getId() {
        return id;
    }

    void acceptRequests(boolean accepts) {
        this.acceptsRequests = accepts;
    }
}
