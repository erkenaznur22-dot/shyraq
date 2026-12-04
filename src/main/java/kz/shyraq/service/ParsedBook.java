package kz.shyraq.service;

import java.util.ArrayList;
import java.util.List;

/** Результат разбора файла книги. */
public class ParsedBook {
    public String title = "";
    public String author = "";
    public String lang = "ru";
    public List<Chapter> chapters = new ArrayList<>();
}
