package com.restaurant.server.protocol;

import java.util.List;

public class Request {

    private String  id;
    private String  type;

    private Integer tableNumber;
    private String  customerName;
    private String  notes;
    private List<ItemRequest> items;

    private String  status;
    private String  orderId;

    private String  itemId;
    private String  itemName;
    private String  itemCategory;
    private Double  itemPrice;
    private String  itemDescription;
    private String  itemImagePath;
    private Boolean available;

    public String  getId()            { return id; }
    public void    setId(String id)   { this.id = id; }

    public String  getType()          { return type; }
    public void    setType(String t)  { this.type = t; }

    public Integer getTableNumber()                    { return tableNumber; }
    public void    setTableNumber(Integer n)           { this.tableNumber = n; }

    public String  getCustomerName()                   { return customerName; }
    public void    setCustomerName(String n)           { this.customerName = n; }

    public String  getNotes()                          { return notes; }
    public void    setNotes(String notes)              { this.notes = notes; }

    public List<ItemRequest> getItems()                { return items; }
    public void    setItems(List<ItemRequest> items)   { this.items = items; }

    public String  getStatus()                         { return status; }
    public void    setStatus(String status)            { this.status = status; }

    public String  getOrderId()                        { return orderId; }
    public void    setOrderId(String orderId)          { this.orderId = orderId; }

    public String  getItemId()                         { return itemId; }
    public void    setItemId(String id)                { this.itemId = id; }

    public String  getItemName()                       { return itemName; }
    public void    setItemName(String n)               { this.itemName = n; }

    public String  getItemCategory()                   { return itemCategory; }
    public void    setItemCategory(String c)           { this.itemCategory = c; }

    public Double  getItemPrice()                      { return itemPrice; }
    public void    setItemPrice(Double p)              { this.itemPrice = p; }

    public String  getItemDescription()                { return itemDescription; }
    public void    setItemDescription(String d)        { this.itemDescription = d; }

    public String  getItemImagePath()                  { return itemImagePath; }
    public void    setItemImagePath(String p)          { this.itemImagePath = p; }

    public Boolean getAvailable()                      { return available; }
    public void    setAvailable(Boolean a)             { this.available = a; }

    public static class ItemRequest {
        private String menuItemId;
        private int    quantity = 1;
        private String specialInstructions;

        public String getMenuItemId()                            { return menuItemId; }
        public void   setMenuItemId(String id)                   { this.menuItemId = id; }
        public int    getQuantity()                              { return quantity; }
        public void   setQuantity(int q)                         { this.quantity = q; }
        public String getSpecialInstructions()                   { return specialInstructions; }
        public void   setSpecialInstructions(String s)           { this.specialInstructions = s; }
    }
}
