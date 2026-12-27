package ai.foroauth.mobile;

import android.content.Context;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Accumulates fragmented streaming tool calls and executes them through LocalToolRegistry with a hard round budget. */
public final class LocalToolAccumulator {
    public static final class Call { public String id = "", name = ""; public final StringBuilder arguments = new StringBuilder(); }
    private final Map<Integer, Call> calls = new TreeMap<>();
    private int rounds = 0;
    public int rounds() { return rounds; }
    public boolean exhausted() { return rounds >= LocalToolRegistry.MAX_ROUNDS; }
    public void beginRound() { rounds++; }
    public void onDelta(int index, String id, String name, String fragment) {
        Call c = calls.get(index); if (c == null) { c = new Call(); calls.put(index, c); }
        if (id != null && !id.isEmpty()) c.id = id; if (name != null && !name.isEmpty()) c.name += name; if (fragment != null) c.arguments.append(fragment);
    }
    public List<Call> snapshot() { return new ArrayList<>(calls.values()); }
    public void clear() { calls.clear(); }
    public JSONObject execute(Context context, List<AppModels.ChatMessage> history, Call call) {
        JSONObject result;
        try { String raw = call.arguments.toString().trim(); JSONObject args = raw.isEmpty() ? new JSONObject() : new JSONObject(raw); result = LocalToolRegistry.execute(context, history, call.name, args); }
        catch (Throwable t) { result = new JSONObject(); try { result.put("ok", false); result.put("error", t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()); } catch (Throwable ignored) {} }
        return result;
    }
    /** Converts accumulated calls to OpenAI Chat Completions assistant.tool_calls array. */
    public org.json.JSONArray chatCompletionsCalls() throws Exception {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (Call c : snapshot()) { JSONObject o = new JSONObject(); o.put("id", c.id); o.put("type", "function"); JSONObject fn = new JSONObject(); fn.put("name", c.name); fn.put("arguments", c.arguments.toString().isEmpty() ? "{}" : c.arguments.toString()); o.put("function", fn); arr.put(o); }
        return arr;
    }
    /** Converts accumulated calls to OpenAI Responses function_call items. */
    public org.json.JSONArray responsesCalls() throws Exception {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (Call c : snapshot()) { JSONObject o = new JSONObject(); o.put("type", "function_call"); o.put("call_id", c.id); o.put("name", c.name); o.put("arguments", c.arguments.toString().isEmpty() ? "{}" : c.arguments.toString()); arr.put(o); }
        return arr;
    }
    /** Converts accumulated calls to Anthropic tool_use content blocks. */
    public org.json.JSONArray anthropicCalls() throws Exception {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (Call c : snapshot()) { JSONObject o = new JSONObject(); o.put("type", "tool_use"); o.put("id", c.id); o.put("name", c.name); try { o.put("input", c.arguments.toString().trim().isEmpty() ? new JSONObject() : new JSONObject(c.arguments.toString())); } catch (Exception e) { o.put("input", new JSONObject()); } arr.put(o); }
        return arr;
    }
}
