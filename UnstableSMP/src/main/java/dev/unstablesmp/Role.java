package dev.unstablesmp;

public enum Role {
    NONE, LAW, BANDIT;

    public static Role parse(String s) {
        if (s == null) return null;
        try {
            return valueOf(s.toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public String key() {
        return name().toLowerCase();
    }
}
