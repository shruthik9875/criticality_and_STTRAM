package memorysystem.APM;

public class APM {
	
	public PredictorTable DBPT;
	public PredictorTable WBPT;
	public PatternSimulator readPatternSimulator;
	public PatternSimulator writePatternSimulator;
	
	public APM()
	{
		DBPT = new PredictorTable();
		WBPT = new PredictorTable();
		readPatternSimulator = new PatternSimulator(64, 12);
		writePatternSimulator = new PatternSimulator(64, 4);
	}
	
	public void coreReadHit(long PC, long lineAddress)/* call for only core read */
	{
		long lastAccessPC = readPatternSimulator.getPCThatLastAccessedLineAddress(lineAddress);
		if(lastAccessPC != -1)
			DBPT.decrementCounter(lastAccessPC);
		long evictedEntryPC = readPatternSimulator.access(PC, lineAddress);
		if(evictedEntryPC != -1)
		{
			DBPT.incrementCounter(evictedEntryPC);
		}
	}
	
	public void prefetchWrite(long lineAddress)
	{
		long evictedEntryPC = readPatternSimulator.access(-1, lineAddress);
		if(evictedEntryPC != -1)
		{
			DBPT.incrementCounter(evictedEntryPC);
		}
		evictedEntryPC = writePatternSimulator.access(-1, lineAddress);
		if(evictedEntryPC != -1)
		{
			WBPT.decrementCounter(evictedEntryPC);
		}
	}
	
	public void coreWriteHit(long PC, long lineAddress)/* call for only core write */
	{
		long lastAccessPC = writePatternSimulator.getPCThatLastAccessedLineAddress(lineAddress);
		if(lastAccessPC != -1)
			WBPT.incrementCounter(lastAccessPC);
		long evictedEntryPC = writePatternSimulator.access(PC, lineAddress);
		if(evictedEntryPC != -1)
		{
			WBPT.decrementCounter(evictedEntryPC);
		}
	}
	
	public boolean isLineDead(long requestingPC)
	{
		return DBPT.predict(requestingPC);
	}
	
	public boolean isWriteBurst(long requestingPC)
	{
		return WBPT.predict(requestingPC);
	}

}
