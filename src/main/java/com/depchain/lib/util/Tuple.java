package com.depchain.lib.util;

import java.io.Serializable;

public class Tuple<X, Y> implements Serializable {
    public final X x;
    public final Y y;
    public Tuple(X x, Y y) {
        this.x = x;
        this.y = y;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Tuple<?, ?> tuple = (Tuple<?, ?>) o;
        return x.equals(tuple.x) && y.equals(tuple.y);
    }

    @Override
    public String toString() {
        return "<" + x + ", " + y + ">";
    }
}
