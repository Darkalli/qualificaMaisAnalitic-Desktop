package com.qualificamaisanaliticinterface.api;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.qualificamaisanaliticinterface.config.AppConfig;
import com.qualificamaisanaliticinterface.features.login.dto.LoginResponse;
import com.qualificamaisanaliticinterface.session.UserSession;

import java.io.Reader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

public class ApiClient {
    private static class SharedClient {
        private static final HttpClient INSTANCE = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }
    private final Gson gson = new Gson();
    private final HttpClient client;
    private final String baseUrl;

    public ApiClient() {
        this(null, AppConfig.apiBaseUrl());
    }

    public ApiClient(HttpClient client, String baseUrl) {
        this.client = client;
        this.baseUrl = baseUrl;
    }

    private HttpClient httpClient() {
        return client == null ? SharedClient.INSTANCE : client;
    }

    public CompletableFuture<String> get(String path) {
        if (path == null || !path.startsWith("/api/")) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException(
                            "Informe um caminho iniciado por /api/."
                    )
            );
        }
        LoginResponse session = UserSession.current();
        if (session == null
                || session.token() == null
                || session.token().isBlank()) {
            return CompletableFuture.failedFuture(
                    new ApiException(401, "Entre novamente para continuar.")
            );
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + session.token())
                .GET()
                .build();
        return httpClient().sendAsync(
                request,
                HttpResponse.BodyHandlers.ofString()
        ).thenApply(response -> {
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }
            String message = switch (status) {
                case 400 -> "Confira os dados enviados na consulta.";
                case 401 -> "Sessão inválida ou expirada. Entre novamente.";
                case 403 -> "Você não tem permissão para esta operação.";
                case 404 -> "Recurso não encontrado.";
                case 409 -> "A operação conflita com os dados existentes.";
                default -> "Não foi possível concluir a consulta.";
            };
            try {
                ErrorDto error = gson.fromJson(response.body(), ErrorDto.class);
                if (error != null && error.message() != null
                        && !error.message().isBlank()) {
                    message = error.message();
                }
            } catch (JsonParseException _) {
            }
            throw new ApiException(status, message);
        });
    }

    public CompletableFuture<String> post(String path, String json) {
        if (path == null || !path.startsWith("/api/")) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException(
                            "Informe um caminho iniciado por /api/."
                    )
            );
        }
        LoginResponse session = UserSession.current();
        if (session == null
                || session.token() == null
                || session.token().isBlank()) {
            return CompletableFuture.failedFuture(
                    new ApiException(401, "Entre novamente para continuar.")
            );
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + session.token())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return httpClient().sendAsync(
                request,
                HttpResponse.BodyHandlers.ofString()
        ).thenApply(response -> {
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }
            String message = switch (status) {
                case 400 -> "Confira os dados enviados na postagem.";
                case 401 -> "Sessão inválida ou expirada. Entre novamente.";
                case 403 -> "Você não tem permissão para esta operação.";
                case 404 -> "Recurso não encontrado.";
                case 409 -> "A operação conflita com os dados existentes.";
                default -> "Não foi possível concluir a consulta.";
            };
            try {
                ErrorDto error = gson.fromJson(response.body(), ErrorDto.class);
                if (error != null && error.message() != null
                        && !error.message().isBlank()) {
                    message = error.message();
                }
            } catch (JsonParseException _) {
            }
            throw new ApiException(status, message);
        });
    }

    public CompletableFuture<String> patch(String path, String json) {
        return sendUpdate(path, json, "PATCH", "Não foi possível concluir a atualização.");
    }

    public CompletableFuture<String> put(String path, String json) {
        return sendUpdate(path, json, "PUT", "Não foi possível concluir a atualização.");
    }

    private CompletableFuture<String> sendUpdate(String path, String json, String method, String failureMessage) {
        if (path == null || !path.startsWith("/api/")) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Informe um caminho iniciado por /api/."));
        }
        LoginResponse session = UserSession.current();
        if (session == null || session.token() == null || session.token().isBlank()) {
            return CompletableFuture.failedFuture(
                    new ApiException(401, "Entre novamente para continuar."));
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + session.token())
                .method(method, HttpRequest.BodyPublishers.ofString(json))
                .build();
        return httpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    int status = response.statusCode();
                    if (status >= 200 && status < 300) {
                        return response.body();
                    }
                    String message = switch (status) {
                        case 400 -> "Confira os dados enviados para a atualização.";
                        case 401 -> "Sessão inválida ou expirada. Entre novamente.";
                        case 403 -> "Você não tem permissão para esta operação.";
                        case 404 -> "Recurso não encontrado.";
                        case 409 -> "A atualização conflita com os dados existentes.";
                        default -> failureMessage;
                    };
                    try {
                        ErrorDto error = gson.fromJson(response.body(), ErrorDto.class);
                        if (error != null && error.message() != null
                                && !error.message().isBlank()) {
                            message = error.message();
                        }
                    } catch (JsonParseException _) {
                    }
                    throw new ApiException(status, message);
                });
    }

    public CompletableFuture<String> delete(String path, String json) {
        if (path == null || !path.startsWith("/api/")) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Informe um caminho iniciado por /api/."));
        }
        LoginResponse session = UserSession.current();
        if (session == null || session.token() == null || session.token().isBlank()) {
            return CompletableFuture.failedFuture(
                    new ApiException(401, "Entre novamente para continuar."));
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + session.token())
                .method("DELETE", HttpRequest.BodyPublishers.ofString(json))
                .build();
        return httpClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }
            String message = switch (status) {
                case 400 -> "Confira os dados enviados para a deleção.";
                case 401 -> "Sessão inválida ou expirada. Entre novamente.";
                case 403 -> "Você não tem permissão para esta operação.";
                case 404 -> "Recurso não encontrado.";
                case 409 -> "A operação conflita com os dados existentes.\nPodem haver dados dependentes deste.";
                default -> "Não foi possível concluir a deleção.";
            };
            try {
                ErrorDto error = gson.fromJson(response.body(), ErrorDto.class);
                if (error != null && error.message() != null
                        && !error.message().isBlank()) {
                    message = error.message();
                }
            } catch (JsonParseException _) {
            }
            throw new ApiException(status, message);
        });
    }

    public CompletableFuture<Object> delete(String path) {
        if (path == null || !path.startsWith("/api/")) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException(
                            "Informe um caminho iniciado por /api/."
                    )
            );
        }
        LoginResponse session = UserSession.current();
        if (session == null
                || session.token() == null
                || session.token().isBlank()) {
            return CompletableFuture.failedFuture(
                    new ApiException(401, "Entre novamente para continuar.")
            );
        }
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + session.token())
                .DELETE()
                .build();
        return httpClient().sendAsync(
                request,
                HttpResponse.BodyHandlers.ofString()
        ).thenApply(response -> {
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return response.body();
            }

            String message = switch (status) {
                case 400 -> "Confira os dados enviados para a deleção.";
                case 401 -> "Sessão inválida ou expirada. Entre novamente.";
                case 403 -> "Você não tem permissão para esta operação.";
                case 404 -> "Recurso não encontrado.";
                case 409 -> "A operação conflita com os dados existentes.\nPodem haver dados dependentes deste.";
                default -> "Não foi possível concluir a deleção.";
            };
            try {
                ErrorDto error = gson.fromJson(response.body(), ErrorDto.class);
                if (error != null && error.message() != null
                        && !error.message().isBlank()) {
                    message = error.message();
                }
            } catch (JsonParseException _) {
            }
            throw new ApiException(status, message);
        });
    }

    public CompletableFuture<byte[]> getPdf(String path) {
        if (path == null || !path.startsWith("/api/")) {
            return CompletableFuture.failedFuture(
                    new IllegalArgumentException("Path must start with /api/.")
            );
        }

        LoginResponse session = UserSession.current();

        if (session == null || session.token() == null
                || session.token().isBlank()) {
            return CompletableFuture.failedFuture(
                    new ApiException(401, "Entre novamente para continuar.")
            );
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(60))
                .header("Accept", "application/pdf, application/json")
                .header("Authorization", "Bearer " + session.token())
                .GET()
                .build();

        return httpClient().sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                .thenApply(response -> {
                    int status = response.statusCode();

                    if (status < 200 || status >= 300) {
                        String message = "Não foi possível baixar o PDF.";

                        try {
                            String json = new String(
                                    response.body(),
                                    StandardCharsets.UTF_8
                            );

                            ErrorDto error = gson.fromJson(json, ErrorDto.class);

                            if (error != null && error.message() != null
                                    && !error.message().isBlank()) {
                                message = error.message();
                            }
                        } catch (JsonParseException ignored) {
                        }

                        throw new ApiException(status, message);
                    }

                    String contentType = response.headers()
                            .firstValue("Content-Type")
                            .orElse("")
                            .split(";", 2)[0]
                            .trim();

                    if (!contentType.equalsIgnoreCase("application/pdf")) {
                        throw new IllegalStateException(
                                "A API não retornou um PDF."
                        );
                    }

                    return response.body();
                });
    }
}
