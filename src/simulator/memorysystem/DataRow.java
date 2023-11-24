package memorysystem;

public class DataRow {
	private long address;
    private boolean isDead;
    private int numWrite;
    private int numAccesses;
    private int readCount;
    private int writeCount;
    private int readSAtCount;
    private int criticalCount;
    private int loadAccessCount;

    // Constructors, getters, setters, etc.

    public DataRow(long address, boolean isDead, int numWrite, int numAccesses, int readCount, int readSAtCount, int criticalCount, int loadAccessCount) {
        this.address = address;
        this.isDead = isDead;
        this.numWrite = numWrite;
        this.numAccesses = numAccesses;
        this.readCount = readCount;
        this.readSAtCount = readSAtCount;
        this.criticalCount = criticalCount;
        this.loadAccessCount = loadAccessCount;
    }

    // Add getters and setters for each field

    public long getAddress() {
        return address;
    }

    public boolean isDead() {
        return isDead;
    }

    public int getNumWrite() {
        return numWrite;
    }

    public int getNumAccesses() {
        return numAccesses;
    }

    public int getReadCount() {
        return readCount;
    }

    public int getReadSAtCount() {
        return readSAtCount;
    }
    
    public int getcriticalCount() {
        return criticalCount;
    }
    
    public int getloadAccessCount() {
        return loadAccessCount;
    }
    
    public void setDead() {
        this.isDead = true;
    }
    
    public void resetDead() {
        this.isDead = false;
    }

	public void incrementrcount() {
		this.readCount= this.readCount+1;
	}
	
	public void incrementsatcount() {
		if(this.readCount<3)
		this.readSAtCount= this.readSAtCount+1;
	}
	
	public void decrementsatcount() {
		if(this.readSAtCount>0)
		this.readSAtCount= this.readSAtCount-1;
	}

	public void incrementWriteCount() {
		this.numWrite= this.numWrite+1;
	}

	public void incrementAccessCount() {
		this.numAccesses= this.numAccesses+1;
	}
	
	public void incrementCriticalCount() {
		this.criticalCount= this.criticalCount+1;
	}
	
	public void incrementloadAccessCount() {
		this.loadAccessCount= this.loadAccessCount+1;
	}
}