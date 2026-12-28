package com.github.catvod.crawler;

import android.content.Context;

import java.util.HashMap;
import java.util.List;

/**
 * catvod / FongMi TV 生态的 spider 宿主基类。
 *
 * 订阅中的 spider 包（classes.dex）里所有 *Guard 类都继承本类，因此宿主必须提供
 * 完全相同包名与方法签名，DexClassLoader 才能成功 verify 并实例化它们。
 * 这里只做接口定义，具体逻辑由动态加载的 spider 实现。
 */
public abstract class Spider {

    public void init(Context context, String extend) throws Exception {
    }

    public String homeContent(boolean filter) throws Exception {
        return "";
    }

    public String homeVideoContent() throws Exception {
        return "";
    }

    public String categoryContent(String tid, String pg, boolean filter,
                                  HashMap<String, String> extend) throws Exception {
        return "";
    }

    public String detailContent(List<String> ids) throws Exception {
        return "";
    }

    public String searchContent(String key, boolean quick) throws Exception {
        return "";
    }

    public String searchContent(String key, boolean quick, String limit) throws Exception {
        return "";
    }

    public String playerContent(String flag, String id, List<String> vipFlags) throws Exception {
        return "";
    }

    public String action(String action) throws Exception {
        return "";
    }

    public boolean manualVideoCheck() {
        return false;
    }

    public boolean isVideoFormat(String url) {
        return false;
    }

    public void destroy() {
    }
}
