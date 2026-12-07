package com.redcheck.backend.exception;

public class McpTokenNotOwnedException extends ResourceNotFoundException {

    public McpTokenNotOwnedException() {
        super("MCP token", "You don't have permission to revoke this MCP token");
    }
}
