package kz.shyraq.service;

import java.util.ArrayList;
import java.util.List;

/** Глава книги: заголовок t и список абзацев p (короткие имена, чтобы JSON был компактным). */
public class Chapter {
    public String t;
    public List<String> p = new ArrayList<>();

    public Chapter() {}
    public Chapter(String t) { this.t = t; }
    public Chapter(String t, List<String> p) { this.t = t; this.p = p; }
}
