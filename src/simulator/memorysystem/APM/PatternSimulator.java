package memorysystem.APM;

public class PatternSimulator {
	
	int numEntries;
	int associativity;
	PatternSimulatorTableEntry[][] patternSimulatorTable;
	
	PatternSimulator(int numEntries, int associativity)
	{
		this.numEntries = numEntries;
		this.associativity = associativity;
		patternSimulatorTable = new PatternSimulatorTableEntry[numEntries][];
		for(int i = 0; i < numEntries; i++)
		{
			patternSimulatorTable[i] = new PatternSimulatorTableEntry[associativity];
			for(int j = 0; j < associativity; j++)
			{
				patternSimulatorTable[i][j] = new PatternSimulatorTableEntry();
			}
		}
	}
	
	long getPCThatLastAccessedLineAddress(long lineAddress)
	{
		for(int i = 0; i < associativity; i++)
		{
			if(patternSimulatorTable[(int)(lineAddress%numEntries)][i].lineAddress == lineAddress)
				return patternSimulatorTable[(int)(lineAddress%numEntries)][i].lastAccessPC;
		}
		
		return -1;
	}
	
	long access(long curAccessPC, long lineAddress)
	{
		for(int i = 0; i < associativity; i++)
		{
			if(patternSimulatorTable[(int)(lineAddress%numEntries)][i].lineAddress == lineAddress)
			{
				PatternSimulatorTableEntry temp = new PatternSimulatorTableEntry(patternSimulatorTable[(int)(lineAddress%numEntries)][i]);
				for(int j = i; j >= 1; j--)
				{
					patternSimulatorTable[(int)(lineAddress%numEntries)][j].copy(patternSimulatorTable[(int)(lineAddress%numEntries)][j-1]);
				}
				patternSimulatorTable[(int)(lineAddress%numEntries)][0].copy(temp);
				//long lastAccessPC = patternSimulatorTable[(int)lineAddress%numEntries][0].lastAccessPC;
				patternSimulatorTable[(int)(lineAddress%numEntries)][0].lastAccessPC = curAccessPC;
				//return lastAccessPC;
				return -1;
			}
		}
		
		long evictedEntryPC = -1;
		if(patternSimulatorTable[(int)(lineAddress%numEntries)][associativity-1].valid == true)
			evictedEntryPC = patternSimulatorTable[(int)(lineAddress%numEntries)][associativity-1].lastAccessPC;
		
		for(int j = associativity-1; j >= 1; j--)
		{
			patternSimulatorTable[(int)(lineAddress%numEntries)][j].copy(patternSimulatorTable[(int)(lineAddress%numEntries)][j-1]);
		}
		patternSimulatorTable[(int)(lineAddress%numEntries)][0].lastAccessPC = curAccessPC;
		patternSimulatorTable[(int)(lineAddress%numEntries)][0].lineAddress = lineAddress;
		patternSimulatorTable[(int)(lineAddress%numEntries)][0].valid = true;
		
		return evictedEntryPC;
	}

}

class PatternSimulatorTableEntry {
	long lastAccessPC;
	long lineAddress;
	boolean valid;
	
	PatternSimulatorTableEntry()
	{
		valid = false;
	}
	
	PatternSimulatorTableEntry(PatternSimulatorTableEntry src)
	{
		this.lastAccessPC = src.lastAccessPC;
		this.lineAddress = src.lineAddress;
		this.valid = src.valid;
	}
	
	void copy(PatternSimulatorTableEntry src)
	{
		this.lastAccessPC = src.lastAccessPC;
		this.lineAddress = src.lineAddress;
		this.valid = src.valid;
	}
}
