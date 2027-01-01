package com.cloudhop.game;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static android.view.KeyEvent.*;
import static com.cloudhop.game.GameView.Page;

/** Explicit D-pad focus graph for the TV canvas. No pointer or keyboard is needed. */
final class TvRemote {
    enum Choice { CHALLENGE, UNTIMED, CLASSIC, HELP, MUSIC, SOUND, UPDATE, RACE, SETTINGS, SKIN,
        GRASS, OCEAN, VOLCANO, POLAR, GALAXY,
        AUTO, STEPS, PASS_CLASSIC, PASS_UNTIMED, PRACTICE, NETWORK, HOME, PLAY, CLOSE, CAMERA }
    static final List<Choice> SKIN_ORDER=Collections.unmodifiableList(Arrays.asList(
            Choice.GRASS,Choice.OCEAN,Choice.VOLCANO,Choice.POLAR,Choice.GALAXY));
    Choice selected=Choice.CHALLENGE;
    private Choice lastMode=Choice.CHALLENGE;
    private Choice lastSkin=Choice.GRASS;

    static Choice savedSkin(String name){
        for(Choice skin:SKIN_ORDER)if(skin.name().equals(name))return skin;
        return Choice.GRASS;
    }

    void enter(Page page) {
        switch(page) {
            case HOME: selected=lastMode; break;
            case GUIDE: selected=Choice.CLOSE; break;
            case LOBBY: selected=Choice.PRACTICE; break;
            case END: case PAUSE: selected=Choice.PLAY; break;
            default: break;
        }
    }
    void remember(Choice choice){lastMode=choice;}

    static boolean directional(int key){
        return key==KEYCODE_DPAD_UP||key==KEYCODE_DPAD_DOWN||key==KEYCODE_DPAD_LEFT||key==KEYCODE_DPAD_RIGHT;
    }
    static boolean confirm(int key){
        return key==KEYCODE_DPAD_CENTER||key==KEYCODE_ENTER||key==KEYCODE_NUMPAD_ENTER||key==KEYCODE_BUTTON_A;
    }
    void move(Page page,int key){
        boolean down=key==KEYCODE_DPAD_DOWN, right=key==KEYCODE_DPAD_RIGHT;
        switch(page){
            case HOME:
                if(selected==Choice.SETTINGS){
                    if(down)selected=Choice.SKIN;
                    else if(key==KEYCODE_DPAD_LEFT)selected=lastMode;
                }else if(selected==Choice.SKIN){
                    if(key==KEYCODE_DPAD_UP)selected=Choice.SETTINGS;
                    else if(down||key==KEYCODE_DPAD_LEFT)selected=lastMode;
                }else if(right&&(selected==Choice.CHALLENGE||selected==Choice.UNTIMED||selected==Choice.CLASSIC)){
                    lastMode=selected;
                    selected=Choice.SETTINGS;
                }else if(selected==Choice.UPDATE){
                    if(down)selected=Choice.RACE;
                    else if(right)selected=Choice.CHALLENGE;
                }else if(selected==Choice.RACE){
                    if(key==KEYCODE_DPAD_UP)selected=Choice.UPDATE;
                    else if(right||down)selected=Choice.CHALLENGE;
                }else if(selected==Choice.CHALLENGE&&(key==KEYCODE_DPAD_LEFT||key==KEYCODE_DPAD_UP)){
                    selected=key==KEYCODE_DPAD_LEFT?Choice.RACE:Choice.UPDATE;
                }else if(key==KEYCODE_DPAD_UP){
                    if(selected==Choice.CLASSIC)selected=Choice.UNTIMED;
                    else if(selected==Choice.UNTIMED)selected=Choice.CHALLENGE;
                    else if(selected!=Choice.CHALLENGE)selected=Choice.CLASSIC;
                }else if(down){
                    if(selected==Choice.CHALLENGE)selected=Choice.UNTIMED;
                    else if(selected==Choice.UNTIMED)selected=Choice.CLASSIC;
                    else if(selected==Choice.CLASSIC)selected=Choice.HELP;
                }else if(selected==Choice.MUSIC)selected=right?Choice.SOUND:Choice.HELP;
                else if((selected==Choice.HELP&&right)||(selected==Choice.SOUND&&!right))selected=Choice.MUSIC;
                break;
            case SETTINGS:
                if(selected==Choice.CLOSE){
                    if(down)selected=Choice.AUTO;
                }else if(selected==Choice.AUTO||selected==Choice.STEPS){
                    if(key==KEYCODE_DPAD_UP)selected=Choice.CLOSE;
                    else if(down)selected=selected==Choice.AUTO?Choice.PASS_CLASSIC:Choice.PASS_UNTIMED;
                    else selected=right?Choice.STEPS:Choice.AUTO;
                }else if(key==KEYCODE_DPAD_UP){
                    selected=selected==Choice.PASS_CLASSIC?Choice.AUTO:Choice.STEPS;
                }else if(!down)selected=right?Choice.PASS_UNTIMED:Choice.PASS_CLASSIC;
                break;
            case SKINS:
                if(selected==Choice.CLOSE){
                    if(down)selected=lastSkin;
                }else if(key==KEYCODE_DPAD_UP){
                    lastSkin=selected;
                    selected=Choice.CLOSE;
                }else if(right||key==KEYCODE_DPAD_LEFT){
                    int index=SKIN_ORDER.indexOf(selected)+(right?1:-1);
                    if(index>=0&&index<SKIN_ORDER.size())selected=SKIN_ORDER.get(index);
                }
                break;
            case LOBBY: selected=right||down?Choice.NETWORK:Choice.PRACTICE;break;
            case END:case PAUSE:selected=right||down?Choice.PLAY:Choice.HOME;break;
            default: break;
        }
    }
}
