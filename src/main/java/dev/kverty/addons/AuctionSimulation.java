package dev.kverty.addons;

import java.util.List;

final class AuctionSimulation {
    private record Listing(String item, int price, int resale) {}

    private static final List<Listing> LISTINGS = List.of(
        new Listing("Diamond Block", 480, 620),
        new Listing("Totem of Undying", 850, 1050),
        new Listing("Shulker Box", 1500, 1700)
    );

    private int balance = 1000;
    private int cursor;
    private int orders;

    int balance() {
        return balance;
    }

    int orders() {
        return orders;
    }

    String step(int maximumPrice, int minimumProfit) {
        Listing listing = LISTINGS.get(cursor);
        cursor = (cursor + 1) % LISTINGS.size();
        String item = listing.item() + " @ " + listing.price();
        int profit = listing.resale() - listing.price();
        if (listing.price() > maximumPrice) return item + " | over price limit";
        if (listing.price() > balance) return item + " | insufficient balance";
        if (profit < minimumProfit) return item + " | profit below minimum";

        orders++;
        balance += profit;
        return item + " | simulated buy and resale +" + profit;
    }
}
