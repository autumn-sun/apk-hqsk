package gc.cp.jsj.network;

import org.json.JSONException;
import org.json.JSONTokener;

public final class Json {
    private Json() {}

    public static Object parse(String text) throws JSONException {
        JSONTokener parser = new JSONTokener(text);
        Object value = parser.nextValue();
        if (parser.nextClean() != 0) throw new JSONException("Unexpected trailing JSON content");
        return value;
    }
}
