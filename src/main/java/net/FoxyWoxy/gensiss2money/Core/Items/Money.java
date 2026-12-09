package net.FoxyWoxy.gensiss2money.Core.Items;

public enum Money {
    CENT("cent", "Cent", "copper_nugget"),
    NICKEL("nickel", "Nickel", "iron_nugget"),
    DIME("dime", "Dime", "gold_nugget"),
    QUARTER("quarter", "Quarter", "amethyst_shard"),
    BILL_1("bill_1", "$1 Bill", "copper_ingot"),
    BILL_2("bill_2", "$2 Bill", "iron_ingot"),
    BILL_5("bill_5", "$5 Bill", "gold_ingot"),
    BILL_10("bill_10", "$10 Bill", "emerald"),
    BILL_20("bill_20", "$20 Bill", "diamond"),
    BILL_50("bill_50", "$50 Bill", "netherite_scrap"),
    BILL_100("bill_100", "$100 Bill", "netherite_ingot"),
    BILL_500("bill_500", "$500 Bill", "diamond_block"),
    BILL_1000("bill_1000", "$1000 Bill", "netherite_block");

    public final String id;
    public final String displayName;
    public final String vanillaModel;

    Money(String id, String displayName, String vanillaModel) {
        this.id = id;
        this.displayName = displayName;
        this.vanillaModel = vanillaModel;
    }
}