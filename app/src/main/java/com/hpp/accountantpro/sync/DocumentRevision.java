package com.hpp.accountantpro.sync;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class DocumentRevision {
    enum Decision { WRITE, ACK, CONFLICT }

    static Decision decide(String base, String remote, String local) {
        if (local.equals(remote)) return Decision.ACK;
        return Objects.equals(base, remote) ? Decision.WRITE : Decision.CONFLICT;
    }

    static String of(Map<String, Object> data) {
        if (data == null) return null;
        Map<String,Object> fields = new TreeMap<>(data);
        for (String key : Arrays.asList("serverUpdatedAt","clientUpdatedAt","createdAt","createdBy","deviceId"))
            fields.remove(key);
        StringBuilder out = new StringBuilder();
        encode(out,fields);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(out.toString().getBytes(StandardCharsets.UTF_8));
            return new java.math.BigInteger(1,digest).toString(16);
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static void encode(StringBuilder out, Object value) {
        if (value instanceof Map) {
            out.append('{');
            Map<?,?> map=(Map<?,?>)value;
            List<String> keys=new ArrayList<>();
            for(Object k:map.keySet()) if(map.get(k)!=null) keys.add((String)k);
            Collections.sort(keys);
            for(String k:keys) { encode(out,k); encode(out,map.get(k)); }
            out.append('}');
        } else if(value instanceof List) {
            out.append('[');
            for(Object item:(List<?>)value) encode(out,item);
            out.append(']');
        } else if(value instanceof Number) {
            out.append('#').append(new BigDecimal(value.toString()).stripTrailingZeros().toPlainString()).append(';');
        } else if(value instanceof String) {
            out.append(((String)value).length()).append(':').append(value);
        } else {
            out.append('!').append(value).append(';');
        }
    }
}
