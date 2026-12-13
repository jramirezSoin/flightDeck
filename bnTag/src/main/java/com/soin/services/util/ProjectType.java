package com.soin.services.util;

public enum ProjectType {
    
    OSB("OSB"),
    SOA("SOA");

    private final String type;

    ProjectType(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }
}
