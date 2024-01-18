package memorysystem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.util.HashMap;
import java.util.Map;

public class DeadWriteRPWTable {
    private Map<Long, DataRow> dataMap;
	private int readCountThreshold = 1;

    public DeadWriteRPWTable() {
        this.dataMap = new HashMap<Long, DataRow>();
    }

    public void addRow(DataRow row) {
        dataMap.put(row.getAddress(), row);
    }

    public DataRow getRowByAddress(long address) {
        return dataMap.get(address);
    }

    public void deleteRowByAddress(long address) {
        dataMap.remove(address);
    }
    
    public void setDeadBit(long address) {
        DataRow row = dataMap.get(address);
        if (row != null) {
            row.setDead();
        } else {
            // Handle the case where the address is not found
            System.out.println("Row with address setDeadBit " + address + " not found.");
            // You can throw an exception or handle it in another way based on your requirements
        }
    }    
    
    public void resetDeadBit(long address) {
        DataRow row = dataMap.get(address);
        if (row != null) {
            row.resetDead();
        } else {
            // Handle the case where the address is not found
            System.out.println("Row with address resetDeadBit " + address + " not found.");
            // You can throw an exception or handle it in another way based on your requirements
        }
    }
    
    public void incrementReadCount(long address) {
        DataRow row = dataMap.get(address);
        if (row != null) {
            row.incrementrcount();
        } else {
            // Handle the case where the address is not found
            System.out.println("Row with address incrementReadCount " + address + " not found.");
            // You can throw an exception or handle it in another way based on your requirements
        }
    }
    
    public void checkandIncrementReadSatCount(long address) {
        DataRow row = dataMap.get(address);
        if (row != null) {
			if(row.getReadCount()>readCountThreshold )
            	row.incrementsatcount();
			else
				row.decrementsatcount();
        } else {
            // Handle the case where the address is not found
            System.out.println("Row with address checkandIncrementReadSatCount " + address + " not found.");
            // You can throw an exception or handle it in another way based on your requirements
        }
    }

	public void incrementnumWriteCount(long address) {
		 DataRow row = dataMap.get(address);
	        if (row != null) {
				row.incrementWriteCount();
	        } else {
	            // Handle the case where the address is not found
	            System.out.println("Row with address incrementnumWriteCount " + address + " not found.");
	            // You can throw an exception or handle it in another way based on your requirements
	        }
	}

//	public void incrementnumAccessesCountforAllMembersoftheSet(long address, int assoc) {
//		address= address - (address%assoc);
//		for(int i =0; i<assoc; i++,address++)
//		{
//			DataRow row = dataMap.get(address);
//	        if (row != null) {
//				row.incrementAccessCount();
//	        }
//	        else {
//	            // Handle the case where the address is not found
//	            System.out.println("Row with address incrementnumAccessesCountforAllMembersoftheSet " + address + " not found.");
//	            // You can throw an exception or handle it in another way based on your requirements
//	        }
//		}
//	}

	public void incrementnumAccessesCount(long address) {
		 DataRow row = dataMap.get(address);
	        if (row != null) {
				row.incrementAccessCount();
	        } else {
	            // Handle the case where the address is not found
	            //System.out.println("Row with address incrementnumAccessesCount " + address + " not found.");
	            // You can throw an exception or handle it in another way based on your requirements
	        }
	}

	public void incrementCriticalCount(long address) {
		DataRow row = dataMap.get(address);
        if (row != null) {
			row.incrementCriticalCount();
        } else {
            // Handle the case where the address is not found
            System.out.println("Row with address incrementCriticalCount " + address + " not found.");
            // You can throw an exception or handle it in another way based on your requirements
        }
	}

	public void incrementLoadAccessCount(long address) {
		DataRow row = dataMap.get(address);
        if (row != null) {
			row.incrementloadAccessCount();
        } else {
            // Handle the case where the address is not found
            System.out.println("Row with address incrementLoadAccessCount " + address + " not found.");
            // You can throw an exception or handle it in another way based on your requirements
        }
	}
    
    // Add other methods as needed
}
