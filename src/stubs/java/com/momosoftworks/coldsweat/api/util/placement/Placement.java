package com.momosoftworks.coldsweat.api.util.placement;

public class Placement {
    public static final Placement FIRST = new Placement();
    public static final Placement LAST = new Placement();

    public Placement noDuplicates(Matcher matcher) {
        return this;
    }
}
