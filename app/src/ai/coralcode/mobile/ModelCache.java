package ai.coralcode.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import ai.coralcode.mobile.AppModels.ModelInfo;

/** JSON cache for non-secret model catalogs. */
public final class ModelCache {
    private ModelCache() {}

    public static String encode(List<ModelInfo> models) {
        JSONArray arr = new JSONArray();
        for (ModelInfo m : models) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", m.id);
                o.put("name", m.name);
                o.put("provider", m.provider);
                o.put("protocol", m.protocol);
                o.put("context", m.contextWindow);
                o.put("max", m.maxOutput);
                o.put("reasoning", m.reasoning);
                o.put("image", m.image);
                JSONArray efforts = new JSONArray();
                if (m.efforts != null) for (String e : m.efforts) efforts.put(e);
                o.put("efforts", efforts);
                arr.put(o);
            } catch (Exception ignored) {}
        }
        return arr.toString();
    }

    public static List<ModelInfo> decode(String raw) {
        List<ModelInfo> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                ModelInfo m = new ModelInfo();
                m.id = o.optString("id", "");
                if (m.id.isEmpty()) continue;
                m.name = o.optString("name", m.id);
                m.provider = o.optString("provider", "");
                m.protocol = o.optString("protocol", "chat");
                m.contextWindow = o.optInt("context", 0);
                m.maxOutput = o.optInt("max", 0);
                m.reasoning = o.optBoolean("reasoning", false);
                m.image = o.optBoolean("image", false);
                JSONArray efforts = o.optJSONArray("efforts");
                if (efforts != null) for (int j = 0; j < efforts.length(); j++) {
                    String e = efforts.optString(j, "");
                    if (!e.isEmpty()) m.efforts.add(e);
                }
                out.add(m);
            }
        } catch (Exception ignored) {
            out.clear();
        }
        return out;
    }
}
