package memorysystem.prefetcher;

import memorysystem.Cache;

public abstract class Prefetcher {
	
	Cache associatedCache;
	int numberOfAccesses;
	int numberOfPrefetchesIssued;
	int numberOfUsefulPrefetches;

	public abstract void handleMissAtAddress(long addr);
	
	public int getNumberOfPrefetchesIssued() {
		return numberOfPrefetchesIssued;
	}

	public int getNumberOfUsefulPrefetches() {
		return numberOfUsefulPrefetches;
	}

	public void incrementNumberOfUsefulPrefetches() {
		numberOfUsefulPrefetches++;
	}

}
