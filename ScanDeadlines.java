package app.dalgatv.izle;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

// A socket read timeout alone does not bound a multi-request HLS probe.
// Each job owns its connections and completes the caller's queue exactly once.
final class ScanDeadlines {
 private final ScheduledThreadPoolExecutor clock=new ScheduledThreadPoolExecutor(1);
 private final Set<Future<?>> jobs=ConcurrentHashMap.newKeySet();
 ScanDeadlines(){clock.setRemoveOnCancelPolicy(true);}

 <T> void submit(ExecutorService workers,long millis,Callable<T> read,Consumer<Future<T>> completed){
  Feeds.ScanScope scope=new Feeds.ScanScope();
  class Job extends FutureTask<T>{
   volatile ScheduledFuture<?> waiting,reading;
   Job(){super(()->scope.call(read));}
   void expire(){cancel(true);}
   @Override public void run(){
    if(isDone())return;
    waiting.cancel(false);
    try{
     reading=clock.schedule(this::expire,millis,TimeUnit.MILLISECONDS);
     super.run();
    }catch(RejectedExecutionException closed){expire();}
    finally{if(reading!=null)reading.cancel(false);}
   }
   @Override protected void done(){
    if(waiting!=null)waiting.cancel(false);
    if(reading!=null)reading.cancel(false);
    if(isCancelled()){
     scope.cancel();
     if(workers instanceof ThreadPoolExecutor)((ThreadPoolExecutor)workers).remove(this);
    }
    jobs.remove(this);
    completed.accept(this);
   }
  }
  Job job=new Job();
  jobs.add(job);
  try{
   // A blocked DNS resolver may ignore interrupts. Bound queue time separately.
   job.waiting=clock.schedule(job::expire,90000,TimeUnit.MILLISECONDS);
   workers.execute(job);
  }catch(RejectedExecutionException closed){job.expire();}
 }
 void cancelAll(){for(Future<?> job:new ArrayList<>(jobs))job.cancel(true);}
 void close(){clock.shutdownNow();cancelAll();}
}
