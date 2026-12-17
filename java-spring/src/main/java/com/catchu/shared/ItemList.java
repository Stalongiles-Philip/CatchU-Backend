package com.catchu.shared;

import java.util.List;

/** Every list endpoint answers {"items": [...]}, so fields can be added beside the list later. */
public record ItemList<T>(List<T> items) {}
