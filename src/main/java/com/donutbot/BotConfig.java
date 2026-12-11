package com.donutbot;

public class BotConfig {
    public static boolean enabled = false;
    public static boolean farm = true;
    public static boolean enchant = true;
    public static float lookSpeed = 0.35f;   // 0.05 - 1.0
    public static int clickDelay = 4;        // ticks between GUI clicks
    public static int minLevel = 5;          // don't open anvil below this
    public static float minHealth = 8f;      // stop if health under this
    public static double reach = 3.0;
}
