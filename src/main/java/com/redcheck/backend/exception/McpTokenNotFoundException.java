package com.redcheck.backend.exception;

public class McpTokenNotFoundException extends ResourceNotFoundException {

    public McpTokenNotFoundException(Long id) {
        super("MCP token", "MCP token not found with id: " + id);
    }
}
