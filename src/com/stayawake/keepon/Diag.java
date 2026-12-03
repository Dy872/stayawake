package com.stayawake.keepon;

/** 供界面显示的运行状态快照（进程内静态变量，不落盘） */
public final class Diag {
    public static volatile String fg;
    public static volatile boolean need;
    public static volatile long ts;

    private Diag() {
    }

    public static void update() {
        ts = System.currentTimeMillis();
    }
}
