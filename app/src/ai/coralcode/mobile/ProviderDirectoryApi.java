package ai.coralcode.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ai.coralcode.mobile.AppModels.ModelInfo;

/** Live provider directory backed by models.dev/api.json (330+ providers at the time of writing). */
public final class ProviderDirectoryApi {
    private static final String URL = "https://models.dev/api.json";
    private ProviderDirectoryApi() {}

    public static final class Provider {
        public String id = "", name = "", api = "", npm = "", env = "", doc = "";
        public int modelCount;
        public List<String> models = new ArrayList<>();
        public List<ModelInfo> modelInfos = new ArrayList<>();
        public String protocol() {
            if ("@ai-sdk/openai".equals(npm)) return "responses";
            if ("@ai-sdk/anthropic".equals(npm)) return "anthropic";
            if (npm == null || npm.isEmpty() || "@ai-sdk/openai-compatible".equals(npm)) return "chat";
            return "unsupported";
        }
    }

    public static List<Provider> fetchDirectory() throws Exception {
        Map<String,String> h = new LinkedHashMap<>(); h.put("Accept", "application/json");
        Http.Response r = Http.get(URL, h, 45000);
        if (!r.ok()) throw Http.error(r, "models.dev 제공자 목록을 불러오지 못했습니다");
        JSONObject root = r.json();
        List<Provider> out = new ArrayList<>();
        Iterator<String> keys = root.keys();
        while (keys.hasNext()) {
            String id = keys.next(); JSONObject o = root.optJSONObject(id); if (o == null) continue;
            String api = o.optString("api", "").trim();
            if (!api.startsWith("https://")) continue; // local/placeholder endpoints are not remote providers
            String npm = o.optString("npm", "");
            String protocol = "@ai-sdk/openai".equals(npm) ? "responses" : "@ai-sdk/anthropic".equals(npm) ? "anthropic" : (npm.isEmpty() || "@ai-sdk/openai-compatible".equals(npm)) ? "chat" : "";
            if (protocol.isEmpty()) continue;
            try { URI u = new URI(api); if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null) continue; } catch (Exception e) { continue; }
            Provider p = new Provider(); p.id = id; p.name = o.optString("name", id); p.api = api.replaceAll("/+$", ""); p.npm = npm; p.env = o.optString("env", ""); p.doc = o.optString("doc", "");
            JSONObject models = o.optJSONObject("models");
            if (models != null) {
                Iterator<String> mk = models.keys();
                while (mk.hasNext()) {
                    String mid = mk.next(); p.models.add(mid);
                    JSONObject mo = models.optJSONObject(mid); if (mo == null) continue;
                    ModelInfo mi = new ModelInfo(); mi.id = mid; mi.name = mo.optString("name", mid); mi.provider = "dynamic"; mi.protocol = protocol;
                    JSONObject lim = mo.optJSONObject("limit");
                    if (lim != null) { mi.contextWindow = lim.optInt("context", 0); mi.maxOutput = lim.optInt("output", 0); }
                    mi.reasoning = mo.optBoolean("reasoning", false);
                    JSONObject mod = mo.optJSONObject("modalities");
                    if (mod != null) { JSONArray in = mod.optJSONArray("input"); if (in != null) for (int j = 0; j < in.length(); j++) if ("image".equals(in.optString(j))) mi.image = true; }
                    JSONArray ro = mo.optJSONArray("reasoning_options");
                    if (ro != null) for (int k = 0; k < ro.length(); k++) { JSONObject opt = ro.optJSONObject(k); if (opt == null || !"effort".equals(opt.optString("type"))) continue; JSONArray vals = opt.optJSONArray("values"); if (vals == null) continue; for (int v = 0; v < vals.length(); v++) { String e = vals.optString(v, ""); if (!e.isEmpty() && !mi.efforts.contains(e)) mi.efforts.add(e); } }
                    p.modelInfos.add(mi);
                }
            }
            p.modelCount = p.models.size(); out.add(p);
        }
        Collections.sort(out, new Comparator<Provider>() { @Override public int compare(Provider a, Provider b) {
            int c = Integer.compare(b.modelCount, a.modelCount); return c != 0 ? c : a.name.compareToIgnoreCase(b.name);
        }});
        return out;
    }

    public static List<Provider> search(List<Provider> all, String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return all;
        List<Provider> out = new ArrayList<>();
        for (Provider p : all) if (p.name.toLowerCase(Locale.ROOT).contains(q) || p.id.toLowerCase(Locale.ROOT).contains(q) || p.api.toLowerCase(Locale.ROOT).contains(q)) out.add(p);
        return out;
    }
}
