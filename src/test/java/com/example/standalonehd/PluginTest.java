package com.yourname.standalonehd;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class PluginTest
{
    public static void main(String[] args) throws Exception
    {
        ExternalPluginManager.loadBuiltin(StandaloneHdPlugin.class);
        RuneLite.main(args);
    }
}
