package com.unione.poc;

public final class LoginRoutesTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        check(LoginRoutes.allowed("https://passport2.chaoxing.com/login"));
        check(LoginRoutes.allowed("https://ids6.usst.edu.cn/authserver/login"));
        check(!LoginRoutes.allowed("https://usst.edu.cn.invalid.test/login"));
        check(!LoginRoutes.allowed("https://user@ids6.usst.edu.cn/login"));
        check(!LoginRoutes.allowed("https://ids6.usst.edu.cn:8080/login"));
        String url="http://ids6.usst.edu.cn/authserver/login?service=https%3A%2F%2F1906.usst.edu.cn%2F#page";
        check(LoginRoutes.httpsUpgrade(url,"GET",true).equals("https"+url.substring(4)));
        check(LoginRoutes.httpsUpgrade(url,"POST",true)==null);
        check(LoginRoutes.httpsUpgrade(url,"GET",false)==null);
        check(LoginRoutes.httpsUpgrade("http://unknown.usst.edu.cn/login","GET",true)==null);
        check(LoginRoutes.safeOrigin("https://ids6.usst.edu.cn/authserver/login?ticket=secret").equals("https://ids6.usst.edu.cn"));
        System.out.println("10 login route tests passed");
    }
}
