package com.unione.poc;

import java.net.URI;
import java.util.Locale;
import java.util.Set;
import java.util.Arrays;
import java.util.HashSet;

/** Keep authentication on official HTTPS endpoints; never forward credentials over HTTP. */
final class LoginRoutes {
    private static final Set<String> HTTPS_HOSTS = new HashSet<>(Arrays.asList(
        "i.chaoxing.com", "passport2.chaoxing.com", "usst.fanya.chaoxing.com",
        "1906.usst.edu.cn", "1906home.usst.edu.cn", "ids6.usst.edu.cn", "myportal.usst.edu.cn"));
    private static URI parse(String value) {
        try { return value == null ? null : new URI(value); }
        catch (Exception e) { return null; }
    }
    private static String host(URI u) {
        return u == null || u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.ROOT);
    }
    static boolean allowed(String value) {
        URI u = parse(value);
        if (u == null || !"https".equalsIgnoreCase(u.getScheme()) || u.getRawUserInfo() != null) return false;
        String h = host(u);
        int port=u.getPort();
        // The exact campus learning host may redirect to a dedicated HTTPS port.
        // WebView still validates the server certificate and enforces its network rules.
        if (port != -1 && port != 443 && !(h.equals("1906.usst.edu.cn") && port>0 && port<=65535)) return false;
        return h.equals("usst.edu.cn") || h.endsWith(".usst.edu.cn") || h.equals("chaoxing.com") || h.endsWith(".chaoxing.com");
    }
    static String httpsUpgrade(String value, String method, boolean mainFrame) {
        URI u = parse(value);
        if (!mainFrame || !"GET".equalsIgnoreCase(method) || u == null || !"http".equalsIgnoreCase(u.getScheme()) || u.getRawUserInfo() != null || (u.getPort() != -1 && u.getPort() != 80) || !HTTPS_HOSTS.contains(host(u))) return null;
        String result = "https://" + host(u) + (u.getRawPath() == null ? "" : u.getRawPath());
        if (u.getRawQuery() != null) result += "?" + u.getRawQuery();
        if (u.getRawFragment() != null) result += "#" + u.getRawFragment();
        return allowed(result) ? result : null;
    }
    static String safeOrigin(String value) {
        URI u = parse(value);
        if (u == null || u.getScheme() == null) return "未知地址";
        return u.getScheme() + (host(u).isEmpty() ? "" : "://" + host(u)) + (u.getPort()==-1?"":":"+u.getPort());
    }
    static String rejection(String value) {
        URI u=parse(value);
        if(u==null)return "地址格式无效";
        if(!"https".equalsIgnoreCase(u.getScheme()))return "非 HTTPS 连接";
        if(u.getRawUserInfo()!=null)return "地址包含账号信息";
        String h=host(u);
        if(!(h.equals("usst.edu.cn")||h.endsWith(".usst.edu.cn")||h.equals("chaoxing.com")||h.endsWith(".chaoxing.com")))return "未授权域名";
        return "未支持的端口";
    }
}
