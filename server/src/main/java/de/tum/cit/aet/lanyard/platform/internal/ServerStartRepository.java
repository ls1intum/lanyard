package de.tum.cit.aet.lanyard.platform.internal;

import org.springframework.data.repository.Repository;

interface ServerStartRepository extends Repository<ServerStart, Long> {

    ServerStart save(ServerStart start);
}
