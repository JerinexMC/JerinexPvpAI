package com.jerinex.pvpbot.client;

/** Single owner for BotRinex food use and hotbar restoration. */
public final class EatController {
    public interface Bot {
        int findFoodSlot();
        int selectedSlot();
        boolean isEating();
        void cmd(String action);
        void moveBackward();
        void stopMovement();
    }

    private enum State { IDLE, EQUIP, EATING }
    private State state=State.IDLE;
    private int ticks;
    private int previousSlot=-1;
    private int foodSlot=-1;
    private boolean sawEating;
    private boolean retreating;
    private boolean forceRetreat;

    public boolean busy(){ return state!=State.IDLE; }

    public boolean request(Bot bot){
        if(busy()) return true;
        return bot!=null && request(bot,bot.findFoodSlot(),-1,false);
    }
    public boolean request(Bot bot,int slot){ return request(bot,slot,-1,false); }
    public boolean request(Bot bot,int slot,int returnSlot){ return request(bot,slot,returnSlot,false); }

    public boolean request(Bot bot,int slot,int returnSlot,boolean forceRetreat){
        if(busy()) return true;
        if(bot==null || slot<1 || slot>9) return false;
        int selected=bot.selectedSlot();
        previousSlot=returnSlot>=1 && returnSlot<=9 ? returnSlot
            : (selected>=1 && selected<=9 ? selected : slot);
        foodSlot=slot;
        ticks=0;
        sawEating=false;
        retreating=false;
        this.forceRetreat=forceRetreat;
        bot.cmd("stop");
        if(selected!=foodSlot) bot.cmd("hotbar "+foodSlot);
        state=State.EQUIP;
        return true;
    }

    /** Returns true while eating owns this bot tick. */
    public boolean tick(Bot bot,double enemyDistance){
        if(!busy() || bot==null) return false;
        ticks++;
        if(state==State.EQUIP){
            if(bot.selectedSlot()==foodSlot && ticks>=1){
                bot.cmd("use continuous");
                state=State.EATING;
                ticks=0;
            }else if(ticks>=8){
                finish(bot);
            }
            return true;
        }

        boolean eating=bot.isEating();
        if(eating) sawEating=true;
        if(!sawEating && ticks>12){ finish(bot); return true; }
        // Do not mistake a brief client/server use-state flicker for a completed bite.
        // Normal food use takes about 32 ticks; only finish early after that window.
        if(sawEating && !eating && ticks>=32){ finish(bot); return true; }
        if(ticks>=48){ finish(bot); return true; }

        if(forceRetreat || enemyDistance<=4.0 || (retreating && enemyDistance<6.5)){
            bot.moveBackward();
            retreating=true;
        }else if(retreating){
            bot.stopMovement();
            retreating=false;
        }
        return true;
    }

    /** Adopt an already-running bite without toggling use a second time. */
    public boolean adopt(Bot bot){
        if(busy()) return true;
        if(bot==null || !bot.isEating()) return false;
        int selected=bot.selectedSlot();
        if(selected<1 || selected>9) return false;
        previousSlot=selected;
        foodSlot=selected;
        ticks=0;
        sawEating=true;
        retreating=false;
        forceRetreat=false;
        state=State.EATING;
        return true;
    }

    public void finish(Bot bot){
        if(!busy()) return;
        if(bot!=null){
            bot.cmd("stop");
            if(retreating) bot.stopMovement();
            if(previousSlot>=1 && previousSlot<=9) bot.cmd("hotbar "+previousSlot);
        }
        reset();
    }

    public void reset(){
        state=State.IDLE;
        ticks=0;
        previousSlot=-1;
        foodSlot=-1;
        sawEating=false;
        retreating=false;
        forceRetreat=false;
    }
}
