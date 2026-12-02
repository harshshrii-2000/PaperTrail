package com.papertrail.entity;

/** A document category (workspace-scoped). */
public class Category extends BaseEntity {
    private String name;
    private String description;
    private boolean demo;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public boolean isDemo() { return demo; }
    public void setDemo(boolean demo) { this.demo = demo; }
}
