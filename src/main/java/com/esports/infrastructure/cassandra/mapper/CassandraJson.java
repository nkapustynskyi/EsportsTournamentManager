package com.esports.infrastructure.cassandra.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

final class CassandraJson {
    static final ObjectMapper MAPPER = new ObjectMapper();
    private CassandraJson() { }
    static String write(Object value) {
        try { return MAPPER.writeValueAsString(value); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Could not serialize Cassandra row", e); }
    }
    static <T> T read(String json, Class<T> type) {
        try { return MAPPER.readValue(json, type); }
        catch (JsonProcessingException e) { throw new IllegalStateException("Could not deserialize Cassandra row", e); }
    }
}
