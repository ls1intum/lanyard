package de.tum.cit.aet.lanyard.webapi.internal;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ComposedSchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.servers.Server;

@Configuration
class ApiDescription {

    private static final Map<String, Set<String>> OPTIONAL = Map.ofEntries(Map.entry("ApiProblem", Set.of("detail")),
            Map.entry("CreateProject",
                    Set.of("developersTeamName", "maintainersTeamName", "parentTeamSlug", "acceptsRequests")),
            Map.entry("GitHubMembership", Set.of("invitationUrl")),
            Map.entry("GitHubResourceView", Set.of("parentTeamId")),
            Map.entry("InstallationView", Set.of("installationId", "lastCheckAt", "problem")),
            Map.entry("Maintainer", Set.of("name", "githubLogin", "waitingFor")),
            Map.entry("Me", Set.of("name", "email", "github", "pictureConfirmedAt")),
            Map.entry("OpenState", Set.of("notOpenBecause")),
            Map.entry("OrganizationDetails", Set.of("githubOrgId", "installation")),
            Map.entry("OwnMembership", Set.of("startsAt", "endsAt", "endedAt", "endReason")),
            Map.entry("OwnRequest", Set.of("decidedAt", "rejectionComment")), Map.entry("Requester", Set.of("name")),
            Map.entry("ReviewItem", Set.of("rejectionComment")), Map.entry("TeamView", Set.of("githubTeamId")));

    /** The version comes from the Gradle build (build-info.properties), so the API description follows releases. */
    @Bean
    OpenAPI lanyardApi(ObjectProvider<BuildProperties> build) {
        BuildProperties properties = build.getIfAvailable();
        String version = properties == null ? "unknown" : properties.getVersion();
        return new OpenAPI().info(new Info().title("Lanyard API").version(version))
                .servers(List.of(new Server().url("/")));
    }

    @Bean
    OpenApiCustomizer problemResponses() {
        return api -> {
            var problem = new ObjectSchema();
            problem.addProperty("type", new StringSchema());
            problem.addProperty("title", new StringSchema());
            problem.addProperty("status", new IntegerSchema());
            problem.addProperty("detail", new StringSchema());
            problem.addProperty("code", new StringSchema());
            problem.setRequired(List.of("type", "title", "status", "code"));
            api.getComponents().addSchemas("ApiProblem", problem);
            var schemas = api.getComponents().getSchemas();
            schemas.forEach((name, model) -> {
                Schema<?> schema = model;
                if (schema.getProperties() != null) {
                    schema.setRequired(schema.getProperties().keySet().stream()
                            .filter(field -> !OPTIONAL.getOrDefault(name, Set.of()).contains(field)).sorted().toList());
                }
            });
            schemas.get("Conduct").addProperty("guidelines",
                    new ComposedSchema().addOneOfItem(new Schema<>().$ref("#/components/schemas/ConductText"))
                            .addOneOfItem(new Schema<>().type("null")));
            var result = new ComposedSchema()
                    .addOneOfItem(new Schema<>().$ref("#/components/schemas/ProjectSetupPreview"))
                    .addOneOfItem(new Schema<>().$ref("#/components/schemas/ProjectDetails"));
            api.getComponents().addSchemas("CreateProjectResult", result);
            var createProject = api.getPaths().get("/api/organizations/{id}/projects").getPost().getResponses();
            for (String status : List.of("200", "201")) {
                createProject.get(status).getContent().get("application/json")
                        .setSchema(new Schema<>().$ref("#/components/schemas/CreateProjectResult"));
            }
            api.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
                var schema = new Schema<>().$ref("#/components/schemas/ApiProblem");
                var content = new Content().addMediaType("application/problem+json", new MediaType().schema(schema));
                operation.getResponses().addApiResponse("default",
                        new ApiResponse().description("Error").content(content));
            }));
        };
    }
}
