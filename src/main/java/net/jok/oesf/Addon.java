package net.jok.oesf;

import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class Addon extends MeteorAddon {
    public static final Category CATEGORY = new Category("Jok Tools");

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public void onInitialize() {
        Modules.get().add(new StrongholdFinder());
        Modules.get().add(new BedrockExport());
        Modules.get().add(new SeedFinder());
        Modules.get().add(new UiExport());
        Modules.get().add(new LocalCrack());
    }

    @Override
    public String getPackage() {
        return "net.jok.oesf";
    }
}
