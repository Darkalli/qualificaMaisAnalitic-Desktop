package com.qualificamaisanaliticinterface.features.registers;

import com.google.gson.Gson;
import com.qualificamaisanaliticinterface.api.ApiClient;
import com.qualificamaisanaliticinterface.api.ApiException;
import com.qualificamaisanaliticinterface.features.registers.dto.SheetsPendingDto.*;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

class SheetsPendingService {
    private static final String PATH = "/api/sheets/pending-registrations";

    private final ApiClient api;
    private final Gson gson = new Gson();

    SheetsPendingService() {
        this(new ApiClient());
    }

    SheetsPendingService(ApiClient api) {
        this.api = api;
    }

    CompletableFuture<List<Summary>> findAll() {
        return api.get(PATH).thenApply(json -> List.of(gson.fromJson(json, Summary[].class)));
    }

    CompletableFuture<Detail> find(long id) {
        return api.get(PATH + "/" + id).thenApply(json -> gson.fromJson(json, Detail.class));
    }

    CompletableFuture<Correction> correct(long id, Change change) {
        return api.patch(PATH + "/" + id, gson.toJson(change))
                .thenApply(json -> gson.fromJson(json, Correction.class));
    }

    CompletableFuture<Void> delete(long id) {
        return api.delete(PATH + "/" + id).thenAccept(body -> {});
    }

    static String message(Throwable failure, String fallback) {
        return unwrap(failure) instanceof ApiException apiError ? apiError.getMessage() : fallback;
    }

    static int status(Throwable failure) {
        return unwrap(failure) instanceof ApiException apiError ? apiError.getStatusCode() : 0;
    }

    private static Throwable unwrap(Throwable failure) {
        while (failure instanceof CompletionException && failure.getCause() != null) {
            failure = failure.getCause();
        }
        return failure;
    }
}
