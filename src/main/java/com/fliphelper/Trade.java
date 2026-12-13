package com.fliphelper;

class Trade
{
    final int id;
    final String name;
    final boolean buy;
    final long qty;
    final long price;
    final long time;

    Trade(int id, String name, boolean buy, long qty, long price, long time)
    {
        this.id = id;
        this.name = name;
        this.buy = buy;
        this.qty = qty;
        this.price = price;
        this.time = time;
    }
}
