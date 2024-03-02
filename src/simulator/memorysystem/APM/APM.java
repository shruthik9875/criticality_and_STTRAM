package memorysystem.APM;

public class APM {
	
	public PredictorTable DBPT;
	public PredictorTable WBPT;
	public PatternSimulator readPatternSimulator;
	public PatternSimulator writePatternSimulator;
	
	public APM(int dbpt, int wbpt, int ptsize, int RPSsize, int RPSassociativity, int WPSsize, int WPSassociativity)
	{
		DBPT = new PredictorTable(dbpt, ptsize);
		WBPT = new PredictorTable(wbpt, ptsize);
		readPatternSimulator = new PatternSimulator(RPSsize, RPSassociativity);
		writePatternSimulator = new PatternSimulator(WPSsize, WPSassociativity);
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
	
	public boolean isLineDeadByPC(long requestingPC)
	{
		return DBPT.predict(requestingPC);
	}
	
	public boolean isLineDeadByAddress(long address)
	{
		long lineAddress = address >>> 6; //hard-coded for 64B block size
		long lastAccessPC = readPatternSimulator.getPCThatLastAccessedLineAddress(lineAddress);
		return DBPT.predict(lastAccessPC);
	}
	
	public boolean isLineDeadByLineAddress(long lineAddress)
	{
		long lastAccessPC = readPatternSimulator.getPCThatLastAccessedLineAddress(lineAddress);
		return DBPT.predict(lastAccessPC);
	}
	
	public boolean isWriteBurstByPC(long requestingPC)
	{
		return WBPT.predict(requestingPC);
	}
	
	public boolean isWriteBurstByAddress(long address)
	{
		long lineAddress = address >>> 6; //hard-coded for 64B block size
		long lastAccessPC = writePatternSimulator.getPCThatLastAccessedLineAddress(lineAddress);
		return WBPT.predict(lastAccessPC);
	}
	
	public boolean isWriteBurstByLineAddress(long lineAddress)
	{
		long lastAccessPC = writePatternSimulator.getPCThatLastAccessedLineAddress(lineAddress);
		return WBPT.predict(lastAccessPC);
	}

}
