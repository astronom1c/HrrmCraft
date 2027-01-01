package dev.hrrmcraft;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import static dev.hrrmcraft.Town.Visitor;

/** Wallet <-> physical coin exchange. Only successful inventory transactions affect balance. */
final class Bank {
    static Item coin(int value){return switch(value){
        case 1->HrrmCraft.COPPER_COIN.get();case 10->HrrmCraft.GOLD_COIN.get();case 100->HrrmCraft.DIAMOND_COIN.get();default->null;};}
    static int value(ItemStack stack){
        if(stack.is(HrrmCraft.COPPER_COIN.get()))return 1;
        if(stack.is(HrrmCraft.GOLD_COIN.get()))return 10;
        if(stack.is(HrrmCraft.DIAMOND_COIN.get()))return 100;return 0;
    }
    static boolean withdraw(ServerPlayer player,Visitor g,int amount){
        Item item=coin(amount);
        if(item==null||g.wallet<amount||player.isCreative()||player.isSpectator())return false;
        ItemStack stack=new ItemStack(item);
        if(!player.getInventory().add(stack)||!stack.isEmpty())return false;
        g.wallet-=amount;return true;
    }
    static boolean deposit(ServerPlayer player,Visitor g){
        if(player.isCreative()||player.isSpectator())return false;
        ItemStack stack=player.getMainHandItem();int each=value(stack);
        if(each==0||stack.isEmpty())return false;
        long total=(long)each*stack.getCount(),balance=(long)g.wallet+total;
        if(balance>1_000_000_000L||balance<0)return false;
        g.wallet=(int)balance;stack.shrink(stack.getCount());return true;
    }
}