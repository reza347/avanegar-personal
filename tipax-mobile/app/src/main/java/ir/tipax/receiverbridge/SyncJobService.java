package ir.tipax.receiverbridge;
import android.app.job.JobParameters;
import android.app.job.JobService;
public class SyncJobService extends JobService {
  @Override public boolean onStartJob(JobParameters p) {
    new Thread(()->{ try{SyncCore.sync(getApplicationContext());}catch(Exception ignored){}
      jobFinished(p,false); }).start();
    return true;
  }
  @Override public boolean onStopJob(JobParameters p){return true;}
}