package com.qualificamaisanaliticinterface.api;

public class ApiException extends RuntimeException{
    private final int statusCode;

    public ApiException(int statusCode, String message){
        super(message);
        this.statusCode = statusCode;
    }

    public boolean isDuplicateRecord() {
        return statusCode == 409 && "Já existe um registro com os dados informados.".equals(getMessage());
    }

    public int getStatusCode() {
        return statusCode;
    }
}