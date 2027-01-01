package dev.hrrmcraft;

import java.util.*;
import java.util.regex.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Localized display names; UUIDs and persistent canonical names never change. */
final class Names {
    static final Map<String,String> RU=Map.ofEntries(Map.entry("Ari","Ари"),Map.entry("Nora","Нора"),Map.entry("Bruno","Бруно"),Map.entry("Luka","Лука"),Map.entry("Marta","Марта"),Map.entry("Finn","Финн"),Map.entry("Alva","Альва"),Map.entry("Boris","Борис"),Map.entry("Vito","Вито"),Map.entry("Dora","Дора"),Map.entry("Pip","Пип"),Map.entry("Milo","Майло"),Map.entry("Ada","Ада"),Map.entry("Gleb","Глеб"),Map.entry("Lina","Лина"),Map.entry("Otto","Отто"),Map.entry("Kira","Кира"),Map.entry("Tim","Тим"),Map.entry("Sima","Сима"),Map.entry("Nils","Нильс"),Map.entry("Mira","Мира"),Map.entry("Lars","Ларс"),Map.entry("Ida","Ида"),Map.entry("Kai","Кай"));
    static String local(String value,boolean russian){
        if(!russian||value==null)return value;
        Matcher m=Pattern.compile("[A-Za-z]+").matcher(value);StringBuilder out=new StringBuilder();while(m.find())m.appendReplacement(out,Matcher.quoteReplacement(RU.getOrDefault(m.group(),m.group())));m.appendTail(out);return out.toString();
    }
    static MutableComponent label(String value){
        int space=value.indexOf(' ');String stem=space<0?value:value.substring(0,space);
        String suffix=space<0?"":value.substring(space);
        return (RU.containsKey(stem)?Component.translatableWithFallback("hc.name."+stem.toLowerCase(Locale.ROOT),stem):Component.literal(stem)).append(suffix);
    }
}