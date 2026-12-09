package net.FoxyWoxy.gensiss2money.Core.Items;

public enum Money {
    CENT("cent", "Cent", "copper_nugget", 1),
    NICKEL("nickel", "Nickel", "iron_nugget", 5),
    DIME("dime", "Dime", "gold_nugget", 10),
    QUARTER("quarter", "Quarter", "amethyst_shard", 25),
    BILL_1("bill_1", "$1 Bill", "copper_ingot", 100),
    BILL_2("bill_2", "$2 Bill", "iron_ingot", 200),
    BILL_5("bill_5", "$5 Bill", "gold_ingot", 500),
    BILL_10("bill_10", "$10 Bill", "emerald", 1000),
    BILL_20("bill_20", "$20 Bill", "diamond", 2000),
    BILL_50("bill_50", "$50 Bill", "netherite_scrap", 5000),
    BILL_100("bill_100", "$100 Bill", "netherite_ingot", 10000),
    BILL_500("bill_500", "$500 Bill", "diamond_block", 50000),
    BILL_1000("bill_1000", "$1000 Bill", "netherite_block", 100000);

    public final String id;
    public final String displayName;
    public final String vanillaModel;
    public final int cents;

    Money(String id, String displayName, String vanillaModel, int cents) {
        this.id = id;
        this.displayName = displayName;
        this.vanillaModel = vanillaModel;
        this.cents = cents;
    }
}