package gc.cp.jsj.feature.recipe.common.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/** Java 8 implementation so the feature also runs on Android 9 without library desugaring. */
public final class ImmutableLists {
    private ImmutableLists() {}
    public static <T> List<T> copyOf(Collection<T> values) {
        return Collections.unmodifiableList(new ArrayList<>(values));
    }
}
